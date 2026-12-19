package mio.lock.kill.core.aianalyze

import android.content.Context
import mio.lock.kill.core.aianalyze.ai.AiClient
import mio.lock.kill.core.aianalyze.ai.AiReport
import mio.lock.kill.core.aianalyze.ai.ChatMessage
import mio.lock.kill.core.aianalyze.apk.DexCache
import mio.lock.kill.core.aianalyze.apk.ManifestReader
import mio.lock.kill.core.aianalyze.apk.SmaliProvider
import mio.lock.kill.core.aianalyze.apk.StringSearcher
import mio.lock.kill.core.aianalyze.tools.ToolRegistry
import mio.lock.kill.core.aianalyze.tools.ToolResult
import org.json.JSONObject
import java.io.File

class AiAnalyzer(
    private val context: Context,
    private val client: AiClient,
    private val maxSteps: Int = 30,
) {

    private var finalizeRequested = false

    suspend fun analyze(
        packageName: String,
        tryDecryptPassword: Boolean,
        onStep: (stepCount: Int, desc: String, detail: String) -> Unit,
    ): AiReport {
        val (manifestJson, apkPath) = ManifestReader.fromInstalled(context, packageName)
            ?: throw RuntimeException("无法读取 $packageName 的 manifest")

        val apkFile = File(apkPath)
        if (!apkFile.exists()) throw RuntimeException("APK 不存在: $apkPath")

        val dex = DexCache.load(apkFile)
        val smali = SmaliProvider(dex)
        val searcher = StringSearcher(dex)

        val tools = ToolRegistry(
            context = context,
            dex = dex,
            smali = smali,
            searcher = searcher,
            manifestJson = manifestJson,
            appPackage = packageName,
            apkFile = apkFile,
            enableJs = tryDecryptPassword,
        )

        val messages = mutableListOf<ChatMessage>()
        messages.add(ChatMessage.system(
            if (tryDecryptPassword) BASE_PROMPT + "\n\n" + PASSWORD_PROMPT
            else BASE_PROMPT
        ))
        messages.add(ChatMessage.user(buildUserPrompt(packageName, manifestJson, tryDecryptPassword)))

        val isUnlimited = maxSteps == Int.MAX_VALUE || maxSteps <= 0
        val hardLimit = if (isUnlimited) 500 else maxSteps
        val remindAt = if (isUnlimited) Int.MAX_VALUE else (hardLimit * 0.8).toInt().coerceAtLeast(1)

        var step = 0
        while (step < hardLimit) {
            step++

            if (!isUnlimited && !finalizeRequested && step >= remindAt) {
                finalizeRequested = true
                messages.add(ChatMessage.user(
                    "警告：已用 $step / $hardLimit 步。如果已有足够证据，立即调用 finish_analysis 输出报告。"
                ))
                onStep(step, "注入提醒（即将超时，准备输出报告）", "")
            }

            val resp = try {
                client.chat(messages, tools.definitions())
            } catch (e: Exception) {
                throw RuntimeException("AI 请求失败: ${e.message}")
            }

            val thinking = resp.content ?: ""
            if (thinking.isNotBlank()) onStep(step, "思考中…", thinking)

            if (resp.toolCalls.isEmpty()) {
                if (thinking.isBlank()) {
                    messages.add(ChatMessage.user("请继续分析，或调用 finish_analysis 输出结构化报告。"))
                    continue
                }
                messages.add(ChatMessage.assistant(thinking, emptyList()))
                return AiReport(
                    verdict = "unknown", type = "other", confidence = "low",
                    password = null, passwordMethod = null,
                    evidences = emptyList(), suggestion = "", markdown = thinking,
                )
            }

            messages.add(ChatMessage.assistant(resp.content, resp.toolCalls))

            for (call in resp.toolCalls) {
                val desc = describeTool(call.name, call.argumentsJson)
                onStep(step, desc, "参数：${call.argumentsJson}")

                when (val result = tools.execute(call.name, call.argumentsJson)) {
                    is ToolResult.Finish -> {
                        val report = AiReport.fromJson(result.reportJson)
                        return report ?: AiReport(
                            verdict = "unknown", type = "other", confidence = "low",
                            password = null, passwordMethod = null,
                            evidences = emptyList(), suggestion = "",
                            markdown = result.reportJson,
                        )
                    }
                    is ToolResult.Continue -> {
                        messages.add(ChatMessage.toolResult(call.id, result.output))
                        onStep(step, desc, "返回：\n${result.output.take(2000)}")
                    }
                }
            }
        }

        return AiReport(
            verdict = "unknown", type = "other", confidence = "low",
            password = null, passwordMethod = null,
            evidences = emptyList(), suggestion = "",
            markdown = "分析达到最大步数（$maxSteps），未能得出结论。",
        )
    }

    private fun describeTool(name: String, argsJson: String): String {
        val args = runCatching { JSONObject(argsJson) }.getOrElse { JSONObject() }
        return when (name) {
            "read_smali_class" -> "读类 ${args.optString("class_name")}"
            "list_classes_in_package" -> "列包 ${args.optString("package")}"
            "list_resources" -> "列资源 ${args.optString("prefix")}"
            "read_apk_resource" -> "读资源 ${args.optString("path")}"
            "read_file" -> "读文件 ${args.optString("path")}"
            "write_file" -> "写文件 ${args.optString("path")}"
            "list_files" -> "列目录 ${args.optString("path")}"
            "run_js" -> "执行 JS 解密"
            "finish_analysis" -> "生成报告"
            else -> name
        }
    }

    private fun buildUserPrompt(pkg: String, manifestJson: String, decrypt: Boolean): String {
        val base = """
            请分析这个 APK：$pkg

            AndroidManifest 摘要：
            $manifestJson

            现在开始分析。先看 manifest 找可疑点，然后【逐个读可疑类的完整代码】，
            不要跳步，不要凭猜测下结论。
        """.trimIndent()
        return if (decrypt) {
            base + "\n\n另外：这是一个锁机病毒，请尽力解出明文密码，填进 finish_analysis 的 password 字段。"
        } else base
    }

    companion object {

        val BASE_PROMPT = """
你是 Android 恶意软件分析专家。

【任务】
判断目标 APK 是否为恶意软件。关注：
1. 锁机 / 勒索：悬浮窗、无障碍、设备管理器、全屏弹窗、勒索文字
2. 隐私窃取：通讯录、短信、位置、相册、剪贴板
3. 恶意扣费：偷发短信、订阅、恶意下载
4. 远控：接收服务器指令、隐藏图标、后台常驻

【不要误报】
很多正常 App 也用悬浮窗 / 无障碍（防锁机工具、输入法、广告拦截）。
判断看实际行为，不是用了什么权限。

【分析流程 - 严格遵循】
1. 先看 manifest，列出可疑权限、导出的组件、可疑类。
2. 【逐个读可疑类的完整代码】，不要只看片段。
3. 找到关键类后，把它调用的 helper 类也读完，直到算法/逻辑全看清。
4. 不要凭猜测下结论。必须找到代码证据才能判定。
5. 证据够了就调 finish_analysis，不要反复搜。
6. 不要因为"想再看一眼"而浪费步数。

【工具】
- read_smali_class: 读类
- list_classes_in_package: 列包
- list_resources: 列资源（res/raw/ 等）
- read_apk_resource: 读资源
- read_file / write_file / list_files
- finish_analysis: 输出结构化报告

【finish_analysis 参数】
- verdict: malicious / suspicious / clean
- type: locker / privacy / billing / remote / clean / other
- confidence: high / medium / low
- password: 无则留空（未启用解密时不要填）
- passwordMethod: 密码获取方式
- evidences: [{className, code, reason}]
- suggestion: 用户该怎么办
- markdown: Markdown 完整报告
        """.trimIndent()

        val PASSWORD_PROMPT = """
【锁机密码解密 - 本轮启用】
1. 密码常放在 res/raw/ 下（gdmm、pin、bahk 等）。
2. 用 list_resources("res/raw/") 列出，read_apk_resource("res/raw/xxx") 读。
3. 找到解密函数后（getsss / decrypt / aes / des 等），用 read_smali_class 读【完整类代码】。
4. 把该类里所有 helper 方法、常量、密钥表全部读完。
5. 确认【完整算法】后，再写一份【完整】的 JS 脚本一次性解密。
6. 【不要写只解一半的脚本】。要么不写，要么写完。
7. 解密后【必须自检】：结果是可读字符串（UTF-8/ASCII）才算成功；乱码/半可读说明算法没读全，回去继续读。
8. 多次解密时把中间结果写进 res 对象，最后 return JSON.stringify(res)。
9. 明文密码填进 finish_analysis 的 password 字段。
        """.trimIndent()
    }
}
