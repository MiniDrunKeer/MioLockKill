package mio.lock.kill.ui.common.viewmodel.kpm

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * MioKPM / KPatch-Next 的全部 shell 交互。
 *
 * 所有控制命令统一走
 *   `/data/adb/modules/KPatch-Next/bin/kpatch kpm ctl0 "MioKPM" "Mio520:<cmd>"`
 * 密码前缀不能省，内核侧对任何非空指令都要求 `Mio520:`，否则返回 deny。
 */
object KpmRepository {

    private const val KPATCH = "/data/adb/modules/KPatch-Next/bin/kpatch"
    private const val KPATCH_MODULE_PROP = "/data/adb/modules/KPatch-Next/module.prop"
    private const val MODULE_NAME = KpmVersions.MODULE_NAME
    private const val PASSWORD = KpmVersions.CONTROL_PASSWORD
    private const val AUTOSTART_SCRIPT = "/data/adb/service.d/kpm_autostart.sh"
    private const val RUNTIME_KPM_PATH = "/data/local/tmp/MioKPM.kpm"
    private const val STAGED_ZIP = "/data/local/tmp/KPatch-Next-Module.zip"
    private const val LOG_TAG = "KpmRepository"

    data class Result(val ok: Boolean, val out: String, val code: Int = -1)

    /** 流式回调：每读到一行内核输出就回调一次，用于界面滚动显示 */
    fun interface LineSink {
        fun onLine(line: String)
    }

    private suspend fun shell(cmd: String, onLine: LineSink? = null): Result =
        withContext(Dispatchers.IO) {
            try {
                val p = ProcessBuilder("su", "-c", cmd)
                    .redirectErrorStream(true)
                    .start()
                val sb = StringBuilder()
                if (onLine == null) {
                    sb.append(p.inputStream.bufferedReader().use { it.readText() }.trim())
                } else {
                    p.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { line ->
                            if (sb.isNotEmpty()) sb.append('\n')
                            sb.append(line)
                            onLine.onLine(line)
                        }
                    }
                }
                val code = p.waitFor()
                Result(code == 0, sb.toString().trim(), code)
            } catch (e: Exception) {
                Result(false, "exec error: ${e.message}")
            }
        }

    // ------------------------------------------------------------ 基础检测

    suspend fun checkRoot(): Boolean = withContext(Dispatchers.IO) {
        try {
            val p = ProcessBuilder("su", "-c", "id").start()
            val out = p.inputStream.bufferedReader().use { it.readText() }
            p.waitFor() == 0 && out.contains("uid=0")
        } catch (_: Exception) {
            false
        }
    }

    /** KPatch-Next 二进制是否可执行 */
    suspend fun checkKPatchInstalled(): Boolean {
        val res = shell("test -x $KPATCH && echo yes || echo no")
        return res.out.contains("yes")
    }

    /** KPatch-Next 模块（含 module.prop）是否已安装 */
    suspend fun checkKPatchModuleInstalled(): Boolean {
        val res = shell("test -f $KPATCH_MODULE_PROP && echo yes || echo no")
        return res.out.contains("yes")
    }

    /** 识别已安装的 Root 管理器，按 [KpmDirs.MANAGERS] 的优先级返回 */
    suspend fun detectManagers(): List<KpmDirs.Manager> {
        val res = shell(KpmDirs.detectCommand())
        val available = res.out.lines()
            .mapNotNull { line ->
                val parts = line.trim().split(" ", limit = 2)
                if (parts.size == 2 && parts[0] == "1") parts[1].trim() else null
            }
            .toSet()
        return KpmDirs.MANAGERS.filter { it.binary in available }
    }

    // ------------------------------------------------------------ 加载模块

    /**
     * 释放内置 MioKPM.kpm 到运行时目录并加载。
     * 若已加载同名模块，先解锁再卸载，避免重复 load 失败或内核 panic。
     */
    suspend fun loadBuiltinModule(context: Context, onLine: LineSink? = null): Result =
        withContext(Dispatchers.IO) {
            try {
                val kpmFile = File(context.filesDir, "kpm/MioKPM.kpm")
                kpmFile.parentFile?.mkdirs()
                context.assets.open("MioKPM.kpm").use { input ->
                    kpmFile.outputStream().use { output -> input.copyTo(output) }
                }
                onLine?.onLine("→ 释放 assets/MioKPM.kpm（${kpmFile.length()} 字节）")

                // App 私有目录 Root 进程读不到，先搬到 /data/local/tmp
                val prepare = shell(
                    "cat \"${kpmFile.absolutePath}\" > $RUNTIME_KPM_PATH && " +
                        "chmod 644 $RUNTIME_KPM_PATH && ls -l $RUNTIME_KPM_PATH",
                    onLine
                )
                if (!prepare.ok) {
                    return@withContext Result(false, "暂存模块失败: ${prepare.out}")
                }

                val loaded = shell("$KPATCH kpm list", onLine)
                if (loaded.out.contains(MODULE_NAME)) {
                    onLine?.onLine("→ 检测到 $MODULE_NAME 已加载，先卸载旧实例")
                    ctl("VU:", onLine)
                    val unload = shell("$KPATCH kpm unload $MODULE_NAME", onLine)
                    onLine?.onLine("→ unload 退出码=${unload.code}")
                    // 等待旧实例的 hook 完全摘除，过早 load 会撞上残留
                    kotlinx.coroutines.delay(800)
                }

                val load = shell("$KPATCH kpm load $RUNTIME_KPM_PATH", onLine)
                onLine?.onLine("→ load 退出码=${load.code}")

                val list = shell("$KPATCH kpm list")
                if (list.out.contains(MODULE_NAME)) {
                    val info = shell("$KPATCH kpm info $MODULE_NAME")
                    onLine?.onLine("→ $MODULE_NAME 已加载")
                    info.out.lines().filter { it.startsWith("version=") }
                        .forEach { onLine?.onLine("   $it") }
                    Result(true, "加载成功")
                } else {
                    Result(
                        false,
                        buildString {
                            appendLine("加载未生效")
                            appendLine("load 输出: ${load.out.ifBlank { "(空)" }}")
                            appendLine("模块列表: ${list.out.ifBlank { "(空)" }}")
                        }.trim()
                    )
                }
            } catch (e: Exception) {
                Result(false, "异常: ${e.message}")
            }
        }

    /**
     * 安装 KPatch-Next 模块。
     *
     * 不让用户自己去管理器里点安装：先探测本机 Root 管理器，
     * 用它的命令行安装，输出实时回传；全部失败或没有管理器时，
     * 把 zip 复制到 [KpmDirs.FALLBACK_SAVE_DIR]，提示用户手动刷入。
     */
    suspend fun installKPatchModule(
        context: Context,
        managers: List<KpmDirs.Manager>,
        onLine: LineSink
    ): Result = withContext(Dispatchers.IO) {
        try {
            val zip = File(context.cacheDir, "KPatch-Next-Module.zip")
            context.assets.open("KPatch-Next-Module.zip").use { input ->
                zip.outputStream().use { output -> input.copyTo(output) }
            }
            onLine.onLine("→ 从 assets 释放 KPatch-Next-Module.zip（${zip.length()} 字节）")

            val staged = shell(
                "cat \"${zip.absolutePath}\" > $STAGED_ZIP && chmod 644 $STAGED_ZIP && ls -l $STAGED_ZIP",
                onLine
            )
            if (!staged.ok) {
                onLine.onLine("⚠ 暂存失败: ${staged.out}")
                return@withContext fallbackCopy(context, onLine, "暂存失败")
            }
            onLine.onLine("→ 已暂存到 $STAGED_ZIP")
            onLine.onLine("")

            if (managers.isEmpty()) {
                onLine.onLine("⚠ 未检测到受支持的 Root 管理器（KernelSU / KernelSU Next / APatch / Magisk）")
                return@withContext fallbackCopy(context, onLine, "未找到 Root 管理器")
            }

            for (manager in managers) {
                onLine.onLine("═══ 尝试 ${manager.displayName} ═══")
                val command = manager.installCommand(STAGED_ZIP)
                onLine.onLine("$ $command")
                val res = shell(command, onLine)
                onLine.onLine("退出码=${res.code}")

                // CLI 有时提前返回，再确认一次模块目录是否真的出现
                val verify = shell("test -f $KPATCH_MODULE_PROP && echo yes || echo no")
                if (verify.out.contains("yes")) {
                    onLine.onLine("✓ ${manager.displayName} 安装成功")
                    return@withContext Result(true, "${manager.displayName} 安装成功")
                }
                onLine.onLine(if (res.ok) "⚠ 命令返回成功，但未检测到模块目录" else "✗ ${manager.displayName} 安装失败")
                onLine.onLine("")
            }
            fallbackCopy(context, onLine, "所有 Root 管理器均安装失败")
        } catch (e: Exception) {
            onLine.onLine("异常: ${e.message}")
            Result(false, "异常: ${e.message}")
        }
    }

    /** 降级方案：把 zip 复制到用户可见目录，让用户自己去管理器里刷入 */
    private suspend fun fallbackCopy(context: Context, onLine: LineSink, reason: String): Result {
        val dir = KpmDirs.FALLBACK_SAVE_DIR
        val target = "$dir/KPatch-Next-Module.zip"
        val src = File(context.cacheDir, "KPatch-Next-Module.zip").absolutePath
        onLine.onLine("")
        onLine.onLine("→ 降级方案：保存到 $target")
        val res = shell(
            "mkdir -p \"$dir\" && cat \"$src\" > \"$target\" && chmod 644 \"$target\" && ls -l \"$target\"",
            onLine
        )
        return if (res.ok) {
            onLine.onLine("✓ 已保存")
            Result(
                false,
                "已保存到：\n$target\n\n请打开 Root 管理器的「模块 → 从本地安装」手动刷入该 zip，刷完重启后再回来点「一键加载」。"
            )
        } else {
            onLine.onLine("✗ 复制失败: ${res.out}")
            Result(false, "$reason，且复制到 $target 失败：${res.out}")
        }
    }

    // ------------------------------------------------------------ 控制指令

    private suspend fun ctl(sub: String, onLine: LineSink? = null): Result =
        shell("$KPATCH kpm ctl0 \"$MODULE_NAME\" '$PASSWORD:$sub'", onLine)

    /** 路径里可能有中文和空格，ctl 参数已被单引号包裹，这里只转义内部单引号 */
    private fun escaped(path: String): String = path.replace("'", "'\\''")

    // 1. 状态
    suspend fun queryStatus(): Result = ctl("S")
    suspend fun queryVersion(): Result = ctl("V:Q")
    suspend fun queryHookFails(): Result = ctl("F:Q")

    // 2. 主防护
    suspend fun enableProtection(): Result = ctl("VT:")
    suspend fun disableProtection(): Result = ctl("VD:")
    suspend fun unlock(): Result = ctl("VU:")

    // 3. 模块目录保护
    suspend fun enableModuleProtect(): Result = ctl("M:1")
    suspend fun disableModuleProtect(): Result = ctl("M:0")
    suspend fun queryModuleProtect(): Result = ctl("M:Q")

    // 4. 告警
    suspend fun queryAlert(): Result = ctl("A:Q")
    suspend fun clearAlert(): Result = ctl("A:R")

    // 5. 自定义目录
    suspend fun enableCustomDir(): Result = ctl("D:1")
    suspend fun disableCustomDir(): Result = ctl("D:0")
    suspend fun addCustomDir(path: String): Result = ctl("D:A:${escaped(path)}")
    suspend fun delCustomDir(path: String): Result = ctl("D:D:${escaped(path)}")

    /** 查询规则列表。内核 v2.01 返回 `状态,条数` 后跟每行一条路径 */
    suspend fun queryCustomDirs(): Result = ctl("D:Q")

    // 6. 掩码
    suspend fun queryMask(): Result = ctl("E:Q")
    suspend fun maskAll(): Result = ctl("E:A")
    suspend fun maskOff(): Result = ctl("E:O")
    suspend fun setMask(mask: Int): Result = ctl("E:S:${KpmDirs.formatMask(mask)}")

    // 7. 记录
    suspend fun queryRecords(): Result = ctl("R:Q")
    suspend fun clearRecords(): Result = ctl("R:C")
    suspend fun setRecordCapacity(n: Int): Result = ctl("R:S:$n")

    // ------------------------------------------------------------ 解析

    data class Status(
        val loaded: Boolean = false,
        val protectionOn: Boolean = false,
        val blockedCount: Long = 0,
        val degraded: Boolean = false,
        val raw: String = ""
    )

    /** 解析 `S`：`<0|1>,<count>[,D]` */
    fun parseStatus(raw: String?): Status {
        val text = raw?.trim().orEmpty()
        val match = Regex("""([01]),(\d+)(,D)?""").find(text)
            ?: return Status(loaded = false, raw = text)
        return Status(
            loaded = true,
            protectionOn = match.groupValues[1] == "1",
            blockedCount = match.groupValues[2].toLongOrNull() ?: 0L,
            degraded = match.groupValues[3].isNotEmpty(),
            raw = text
        )
    }

    data class ModuleStatus(val enabled: Boolean = false, val blockedCount: Long = 0)

    /** 解析 `M:Q`：`<0|1>,<count>` */
    fun parseModuleStatus(raw: String?): ModuleStatus {
        val match = Regex("""([01]),(\d+)""").find(raw?.trim().orEmpty())
            ?: return ModuleStatus()
        return ModuleStatus(
            enabled = match.groupValues[1] == "1",
            blockedCount = match.groupValues[2].toLongOrNull() ?: 0L
        )
    }

    data class HookFailure(val name: String, val code: Int) {
        val reason: String
            get() = when (code) {
                1 -> "符号未找到"
                2 -> "hook 安装失败"
                else -> "错误 $code"
            }

        /** 内核未导出符号导致的已知失败，不影响主防护 */
        val ignorable: Boolean
            get() = name == "blkdev-get" || name == "blkdev-open" || name == "blkdev-ioctl"
    }

    /** 解析 `F:Q`：每行 `<hook名>,<err>`，全部成功时为 `ok` */
    fun parseHookFailures(raw: String?): List<HookFailure> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text == "ok") return emptyList()
        return text.lines().mapNotNull { line ->
            val parts = line.split(",")
            if (parts.size < 2) return@mapNotNull null
            val code = parts[1].trim().toIntOrNull() ?: return@mapNotNull null
            HookFailure(parts[0].trim(), code)
        }
    }

    /** 解析 `D:Q`：首行 `<0|1>,<条数>`，其后每行一条规则 */
    fun parseCustomDirs(raw: String?): List<String> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text == "ok") return emptyList()
        return text.lines()
            .map { it.trim() }
            .filter { it.startsWith("/") }
    }

    /** 解析 `D:Q` 首行里的总开关状态 */
    fun parseCustomDirEnabled(raw: String?): Boolean {
        val first = raw?.trim().orEmpty().lineSequence().firstOrNull() ?: return false
        return first.startsWith("1,")
    }

    /** 解析 `A:Q`：`1,<comm>` 表示有告警 */
    fun parseAlert(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (!text.startsWith("1,")) return null
        return text.removePrefix("1,").trim().takeIf { it.isNotEmpty() && it != "-" }
    }

    // ------------------------------------------------------------ 拦截记录

    data class Record(val time: Long, val comm: String, val op: String, val path: String) {
        val timeText: String
            get() = runCatching {
                SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(time * 1000))
            }.getOrDefault(time.toString())

        val opLabel: String
            get() = KpmDirs.Op.byLogTag(op)?.label ?: op
    }

    /** 解析 `R:Q`：每行 `<timestamp>,<comm>,<op>,<path>` */
    fun parseRecords(raw: String?): List<Record> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text == "ok") return emptyList()
        return text.lines().mapNotNull { line ->
            val parts = line.split(",", limit = 4)
            if (parts.size < 4) return@mapNotNull null
            val ts = parts[0].trim().toLongOrNull() ?: return@mapNotNull null
            Record(ts, parts[1].trim(), parts[2].trim(), parts[3].trim())
        }
    }

    // ------------------------------------------------------------ 开机自启

    suspend fun checkAutoStart(): Boolean {
        val res = shell("test -f $AUTOSTART_SCRIPT && echo yes || echo no")
        return res.out.contains("yes")
    }

    suspend fun setAutoStart(enable: Boolean): Result {
        if (!enable) return shell("rm -f $AUTOSTART_SCRIPT && echo ok")
        val script = """
            #!/system/bin/sh
            # MioKPM 开机自启脚本（由 MioLockKill 生成）
            # 注意：该加载方式未经大量稳定性测试，异常时可能造成开机循环
            until [ "${'$'}(getprop sys.boot_completed)" = "1" ]; do sleep 1; done
            sleep 5
            $KPATCH kpm load $RUNTIME_KPM_PATH
            $KPATCH kpm ctl0 "$MODULE_NAME" 'B:'
        """.trimIndent()
        val base64 = Base64.encodeToString(script.toByteArray(), Base64.NO_WRAP)
        return shell(
            "mkdir -p ${AUTOSTART_SCRIPT.substringBeforeLast('/')} && " +
                "echo '$base64' | base64 -d > $AUTOSTART_SCRIPT && " +
                "chmod 755 $AUTOSTART_SCRIPT && echo ok"
        )
    }

    // ------------------------------------------------------------ 电源 / 卸载

    suspend fun execPowerAction(action: String): Result {
        val cmd = when (action) {
            "reboot" -> "svc power reboot"
            "soft_reboot" -> "setprop ctl.restart zygote"
            "recovery" -> "svc power reboot recovery"
            "bootloader" -> "svc power reboot bootloader"
            "download" -> "reboot download"
            "edl" -> "reboot edl"
            else -> ""
        }
        return if (cmd.isEmpty()) Result(false, "unknown action") else shell(cmd)
    }

    /**
     * 完整卸载流程：先 `VU:` 解锁 10 秒窗口，再 unload。
     * 跳过解锁直接 unload 会触发内核 panic，这是模块有意的防卸载设计。
     */
    suspend fun unloadModule(onLine: LineSink? = null): Result {
        onLine?.onLine("→ 解锁卸载窗口（10 秒）")
        val unlock = ctl("VU:", onLine)
        onLine?.onLine("unlock: ${unlock.out.ifBlank { "(空)" }}")
        val res = shell("$KPATCH kpm unload $MODULE_NAME", onLine)
        onLine?.onLine("unload 退出码=${res.code}")
        val list = shell("$KPATCH kpm list")
        return if (!list.out.contains(MODULE_NAME)) Result(true, "已卸载")
        else Result(false, "卸载未生效: ${list.out}")
    }

    /**
     * 一键卸载：解锁 + 卸载 + 复查，全程在同一个 shell 里连续执行。
     *
     * 手动两步操作时，用户从点「解锁」到点「卸载」往往超过 10 秒窗口，
     * 此时卸载会被拒绝甚至 panic。这里把两步并成一个原子序列，
     * 窗口只用于覆盖命令本身的往返延迟，人手速度不再影响结果。
     *
     * @param onLine 实时输出
     */
    suspend fun unloadNow(onLine: LineSink? = null): Result = withContext(Dispatchers.IO) {
        try {
            onLine?.onLine("▶ 一键卸载开始")

            val before = shell("$KPATCH kpm list")
            if (!before.out.contains(MODULE_NAME)) {
                onLine?.onLine("→ 当前没有已加载的 $MODULE_NAME")
                return@withContext Result(true, "模块未加载，无需卸载")
            }

            /*
             * 同一条 su 命令内完成：解锁 → 立即 unload → 复查列表。
             * 用 ; 而不是 &&，保证即使前一步返回非零也继续尝试并给出完整输出。
             */
            val script =
                "echo '--- unlock ---'; " +
                    "$KPATCH kpm ctl0 \"$MODULE_NAME\" '$PASSWORD:VU:'; " +
                    "echo '--- unload ---'; " +
                    "$KPATCH kpm unload $MODULE_NAME; echo \"unload_rc=\$?\"; " +
                    "echo '--- list ---'; " +
                    "$KPATCH kpm list"

            val res = shell(script, onLine)

            val after = shell("$KPATCH kpm list")
            if (after.out.contains(MODULE_NAME)) {
                onLine?.onLine("✗ 卸载后模块仍在列表中")
                Result(false, "卸载未生效。输出：\n${res.out}")
            } else {
                onLine?.onLine("✓ 模块已卸载")
                Result(true, "已卸载")
            }
        } catch (e: Exception) {
            onLine?.onLine("异常: ${e.message}")
            Result(false, "异常: ${e.message}")
        }
    }

    // ------------------------------------------------------------ 日志

    fun log(message: String) {
        mio.lock.kill.ui.common.viewmodel.log.AppLogger.i(LOG_TAG, message)
    }
}
