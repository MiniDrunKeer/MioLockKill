package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.core.guard.WhitelistStore
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 防护守护（脚本侧）。
 *
 * 脚本只做检测和止血：
 *  - 识别整屏浮层滥用 / 系统拦截弹窗
 *  - 击杀弹窗宿主，把疑似应用回报给 App
 *
 * 处置（卸载 / 隔离）全部由无障碍覆盖层交给用户决定。
 */
object ProtectGuard {

    private const val TAG = "ProtectGuard"

    const val ACTION_SUSPECT = "mio.lock.kill.core.guard.GUARD_SUSPECT"

    val root: String get() = ProtectPaths.root + "/guard"
    val script: String get() = root + "/sh/guard.sh"
    val flag: String get() = root + "/enabled.flag"
    val log: String get() = root + "/guard.log"
    val pidFile: String get() = root + "/guard.pid"
    val lockFile: String get() = root + "/guard.lock"
    val white: String get() = root + "/white.txt"
    val runDir: String get() = root + "/run"

    fun hasPrivilege(): Boolean = FreezeAbility.hasShell()

    fun isRunning(context: Context): Boolean = ScriptIo.aliveByLock(lockFile)

    fun start(context: Context): Boolean {
        if (!hasPrivilege()) {
            AppLogger.w(TAG, "无 Shell 通道，无法启动防护")
            return false
        }
        if (isRunning(context)) {
            AppLogger.i(TAG, "已在运行，跳过")
            return true
        }

        return runCatching {
            ScriptIo.ensureDir(ProtectPaths.root)
            ScriptIo.ensureDir(root)
            ScriptIo.ensureDir(runDir)
            ScriptIo.remove(lockFile)

            syncWhitelist(context)

            val content = ProtectGuardGen.raw()
                .replace("__PKG__", context.packageName)
                .replace("__FLAG__", flag)
                .replace("__LOG__", log)
                .replace("__RUN__", runDir)
                .replace("__WHITE__", white)
                .replace("__PID__", pidFile)
                .replace("__LOCK__", lockFile)
                .replace("__A11Y__", context.packageName + "/" + context.packageName + ".MyAccessibilityService")

            if (!ScriptIo.write(script, content, "755")) {
                AppLogger.e(TAG, "脚本写入失败")
                return false
            }

            ScriptIo.touch(flag)
            ScriptIo.exec("rm -f $runDir/windows.txt $runDir/ov.txt")
            ScriptIo.launchDetached(script)
            Thread.sleep(1200)

            val ok = isRunning(context)
            AppLogger.i(TAG, "start -> running=$ok")
            if (!ok) AppLogger.e(TAG, "启动失败:\n" + ScriptIo.readFile(log, 10))
            ok
        }.getOrElse {
            AppLogger.e(TAG, "start 异常: " + it.message)
            false
        }
    }
    // ============================================================
    // 压制模式开关
    // ============================================================

    /** 压制标志文件：存在时脚本每 0.3 秒抢一次无障碍层级 */
    fun pinFlag(): String = runDir + "/pin.on"

    /**
     * 打开高压制。
     *
     * 面板显示前调用。写法要一次成功，
     * 因为脚本 0.3 秒就会读它，晚一步面板可能就被压下去了。
     */
    fun startPin() {
        ScriptIo.exec("mkdir -p $runDir && touch ${pinFlag()} && chmod 666 ${pinFlag()}")
    }

    /** 关闭高压制，回到 5 秒兜底节奏 */
    fun stopPin() {
        ScriptIo.remove(pinFlag())
    }


    fun stop(context: Context) {
        runCatching {
            ScriptIo.remove(flag)
            val pid = ScriptIo.exec("cat $lockFile 2>/dev/null")?.trim()?.toIntOrNull()
            pid?.let { ScriptIo.killPid(it) }
            ScriptIo.killByPath(script)
            ScriptIo.remove(lockFile)
            ScriptIo.remove(pidFile)
            AppLogger.i(TAG, "stop")
        }
    }

    fun restart(context: Context): Boolean {
        stop(context)
        Thread.sleep(400)
        return start(context)
    }

    /** 白名单同步到脚本可读位置 */
    fun syncWhitelist(context: Context) {
        runCatching {
            val list = WhitelistStore.load(context).toMutableSet()
            list.add(context.packageName)
            list.add("com.acside")
            ScriptIo.ensureDir(root)
            ScriptIo.write(white, list.joinToString("\n"), "644")
        }.onFailure { AppLogger.e(TAG, "syncWhitelist 失败: " + it.message) }
    }

    fun readLog(context: Context, maxLines: Int = 120): String =
        ScriptIo.readFile(log, maxLines)
}
