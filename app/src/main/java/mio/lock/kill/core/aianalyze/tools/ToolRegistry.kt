package mio.lock.kill.core.aianalyze.tools

import android.content.Context
import mio.lock.kill.core.aianalyze.ai.ToolDef
import mio.lock.kill.core.aianalyze.ai.objSchema
import mio.lock.kill.core.aianalyze.apk.ApkResourceReader
import mio.lock.kill.core.aianalyze.apk.DexCache
import mio.lock.kill.core.aianalyze.apk.SmaliProvider
import mio.lock.kill.core.aianalyze.apk.StringSearcher
import mio.lock.kill.core.aianalyze.js.JsBridge
import mio.lock.kill.core.aianalyze.js.JsResult
import mio.lock.kill.core.aianalyze.js.JsSandbox
import org.json.JSONObject
import java.io.File

class ToolRegistry(
    private val context: Context,
    private val dex: DexCache,
    private val smali: SmaliProvider,
    private val searcher: StringSearcher,
    private val manifestJson: String,
    private val appPackage: String,
    private val apkFile: File,
    private val enableJs: Boolean = true,
) {

    private val bridge = JsBridge(
        smaliProvider = { cls -> smali.getSmali(cls) },
        stringSearcher = { kw -> searcher.search(kw).map { it.className }.distinct() },
        manifestJson = { manifestJson },
    )

    fun definitions(): List<ToolDef> {
        val list = mutableListOf(
            ToolDef(
                name = "read_smali_class",
                description = "读取指定 Java 全限定类名的 smali 代码。例：com.evil.Config",
                parameters = objSchema(
                    "class_name" to "Java 全限定类名",
                    required = listOf("class_name")
                )
            ),
            ToolDef(
                name = "list_classes_in_package",
                description = "列出某个包下的所有类，用于了解代码结构。",
                parameters = objSchema(
                    "package" to "包名，例：com.evil",
                    required = listOf("package")
                )
            ),
            ToolDef(
                name = "list_resources",
                description = "列出 APK 内的资源文件。",
                parameters = objSchema(
                    "prefix" to "路径前缀，例：res/raw/",
                    required = listOf("prefix")
                )
            ),
            ToolDef(
                name = "read_apk_resource",
                description = "读取 APK 内资源文件。文本返回原文，二进制返回 Hex。",
                parameters = objSchema(
                    "path" to "资源路径，例：res/raw/gdmm",
                    required = listOf("path")
                )
            ),
            ToolDef(
                name = "read_file",
                description = "读取工作目录 /storage/emulated/0/MioLockKill/ 下的文件。",
                parameters = objSchema(
                    "path" to "相对路径或绝对路径（必须在工作目录内）",
                    required = listOf("path")
                )
            ),
            ToolDef(
                name = "write_file",
                description = "写入文件到工作目录。",
                parameters = objSchema(
                    "path" to "文件路径",
                    "content" to "文件内容",
                    required = listOf("path", "content")
                )
            ),
            ToolDef(
                name = "list_files",
                description = "列出工作目录下的文件。",
                parameters = objSchema(
                    "path" to "目录路径（可为空表示根目录）",
                    required = listOf("path")
                )
            ),
            ToolDef(
                name = "finish_analysis",
                description = """分析完成，输出结构化报告。
verdict: malicious / suspicious / clean
type: locker / privacy / billing / remote / clean / other
confidence: high / medium / low
password: 锁机明文密码（仅当开启了密码解密才需要填）
passwordMethod: 密码获取方式
evidences: [{className, code, reason}]
suggestion: 用户该怎么办
markdown: Markdown 完整报告""",
                parameters = org.json.JSONObject().apply {
                    put("type", "object")
                    put("properties", org.json.JSONObject().apply {
                        put("verdict", org.json.JSONObject().apply {
                            put("type", "string"); put("description", "malicious / suspicious / clean")
                        })
                        put("type", org.json.JSONObject().apply {
                            put("type", "string"); put("description", "locker / privacy / billing / remote / clean / other")
                        })
                        put("confidence", org.json.JSONObject().apply {
                            put("type", "string"); put("description", "high / medium / low")
                        })
                        put("password", org.json.JSONObject().apply {
                            put("type", "string"); put("description", "锁机明文密码，没有就留空")
                        })
                        put("passwordMethod", org.json.JSONObject().apply {
                            put("type", "string"); put("description", "密码获取方式")
                        })
                        put("evidences", org.json.JSONObject().apply {
                            put("type", "array")
                            put("items", org.json.JSONObject().apply {
                                put("type", "object")
                                put("properties", org.json.JSONObject().apply {
                                    put("className", org.json.JSONObject().apply { put("type", "string") })
                                    put("code", org.json.JSONObject().apply { put("type", "string") })
                                    put("reason", org.json.JSONObject().apply { put("type", "string") })
                                })
                            })
                        })
                        put("suggestion", org.json.JSONObject().apply { put("type", "string") })
                        put("markdown", org.json.JSONObject().apply { put("type", "string") })
                    })
                    put("required", org.json.JSONArray(listOf("verdict", "type", "confidence", "markdown")))
                }
            ),
        )

        if (enableJs) {
            list.add(6, ToolDef(
                name = "run_js",
                description = "在沙箱里执行 JavaScript（支持 CryptoJS、pako），用 return 返回结果。用于解密、算法还原。",
                parameters = objSchema(
                    "code" to "JS 代码，最后用 return 返回结果",
                    required = listOf("code")
                )
            ))
        }

        return list
    }

    suspend fun execute(name: String, argsJson: String): ToolResult {
        val args = runCatching { JSONObject(argsJson) }.getOrElse { JSONObject() }
        return when (name) {
            "read_smali_class" -> {
                val cls = args.optString("class_name").trim()
                val code = smali.getSmali(cls)
                if (code == null) ToolResult.Continue("类不存在：$cls")
                else ToolResult.Continue(truncate(code, 16000))
            }
            "list_classes_in_package" -> {
                val pkg = args.optString("package").trim()
                val prefix = "L${pkg.replace('.', '/')}/"
                val list = dex.classNameList
                    .filter { it.startsWith(prefix) }
                    .map { DexCache.toJavaName(it) }
                    .sorted()
                if (list.isEmpty()) ToolResult.Continue("包 $pkg 下没有类")
                else ToolResult.Continue(list.joinToString("\n"))
            }
            "list_resources" -> {
                val prefix = args.optString("prefix", "res/")
                val list = ApkResourceReader.listResources(apkFile, prefix)
                if (list.isEmpty()) ToolResult.Continue("资源为空：$prefix")
                else ToolResult.Continue(list.take(200).joinToString("\n"))
            }
            "read_apk_resource" -> {
                val path = args.optString("path")
                val content = ApkResourceReader.readResource(apkFile, path)
                if (content == null) ToolResult.Continue("读取失败：$path")
                else ToolResult.Continue(truncate(content, 16000))
            }
            "read_file" -> {
                val p = args.optString("path")
                val txt = bridge.readFile(p)
                if (txt == null) ToolResult.Continue("读取失败或文件不存在：$p")
                else ToolResult.Continue(truncate(txt, 12000))
            }
            "write_file" -> {
                val p = args.optString("path")
                val c = args.optString("content")
                val ok = bridge.writeFile(p, c)
                ToolResult.Continue(if (ok) "写入成功：$p" else "写入失败：$p")
            }
            "list_files" -> {
                val p = args.optString("path")
                val list = bridge.listFiles(p)
                if (list.isEmpty()) ToolResult.Continue("目录为空或不存在：$p")
                else ToolResult.Continue(list.joinToString("\n"))
            }
            "run_js" -> {
                if (!enableJs) return ToolResult.Continue("JS 未启用")
                val code = args.optString("code")
                JsSandbox.init(context)
                when (val r = JsSandbox.run(code, bridge)) {
                    is JsResult.Success -> ToolResult.Continue(truncate(r.value, 12000))
                    is JsResult.Error -> ToolResult.Continue("JS 执行错误：${r.message}")
                }
            }
            "finish_analysis" -> ToolResult.Finish(args.toString())
            else -> ToolResult.Continue("未知工具：$name")
        }
    }

    private fun truncate(s: String, max: Int): String =
        if (s.length <= max) s else s.substring(0, max) + "\n... [已截断，原长 ${s.length}]"
}

sealed interface ToolResult {
    data class Continue(val output: String) : ToolResult
    data class Finish(val reportJson: String) : ToolResult
}
