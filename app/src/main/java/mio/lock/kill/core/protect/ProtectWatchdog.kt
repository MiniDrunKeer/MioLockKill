package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 看门狗（脚本侧）。
 *
 * 独立于 App 进程：即使 App 被杀、脚本被 kill，
 * 只要 watch.flag 还在，15 秒内会被重新拉起。
 *
 * 自身也带独占锁，绝不允许两个看门狗并存（v4 的启动风暴根源）。
 */
object ProtectWatchdog {

    private const val TAG = "ProtectWatchdog"

    val root: String get() = ProtectPaths.root
    val script: String get() = root + "/watchdog.sh"
    val flag: String get() = root + "/watch.flag"
    val log: String get() = root + "/watchdog.log"
    val pidFile: String get() = root + "/watchdog.pid"
    val lockFile: String get() = root + "/watchdog.lock"

    fun isRunning(context: Context): Boolean = ScriptIo.aliveByLock(lockFile)

    fun start(context: Context): Boolean {
        if (!FreezeAbility.hasShell()) return false
        if (isRunning(context)) {
            AppLogger.i(TAG, "已在运行，跳过")
            return true
        }

        return runCatching {
            ScriptIo.ensureDir(root)
            ScriptIo.remove(lockFile)

            val content = ProtectWatchdogGen.raw()
                .replace("__APP__", context.packageName)
                .replace("__ROOT__", root)
                .replace("__GUARD__", ProtectGuard.script)
                .replace("__RESCUE__", ProtectRescue.script)
                .replace("__QUAR__", ProtectQuarantine.script)
                .replace("__WDFLAG__", flag)
                .replace("__WDLOCK__", lockFile)

            if (!ScriptIo.write(script, content, "755")) return false

            ScriptIo.touch(flag)
            ScriptIo.launchDetached(script)
            Thread.sleep(1000)

            val ok = isRunning(context)
            AppLogger.i(TAG, "start -> running=$ok")
            ok
        }.getOrElse {
            AppLogger.e(TAG, "start 异常: " + it.message)
            false
        }
    }

    fun stop(context: Context) {
        runCatching {
            ScriptIo.remove(flag)
            val pid = ScriptIo.exec("cat $lockFile 2>/dev/null")?.trim()?.toIntOrNull()
            pid?.let { ScriptIo.killPid(it) }
            ScriptIo.killByPath(script)
            ScriptIo.remove(lockFile)
            ScriptIo.remove(pidFile)
        }
    }

    fun readLog(maxLines: Int = 80): String = ScriptIo.readFile(log, maxLines)
}
