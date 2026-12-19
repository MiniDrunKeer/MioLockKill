package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 反保活巡检器。
 *
 * 每 30 秒扫一次：
 *  1. 自己的守护脚本被杀 → 重启
 *  2. 清掉其他 App 在 /data/local/tmp 下的守护脚本和进程
 *
 * 这是"对等互杀"：对手能按 UID 杀我们，我们同样能杀它。
 * 有 root 时本脚本以 uid=0 运行，对手的 kill 会被拒绝。
 */
object ProtectKeeper {

    private const val TAG = "ProtectKeeper"

    val root: String get() = ProtectPaths.root
    val script: String get() = root + "/k.sh"
    val flag: String get() = root + "/w.flag"
    val log: String get() = root + "/k.log"
    val lockFile: String get() = root + "/k.l"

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

            val content = ProtectKeeperGen.raw()
                .replace("__ROOT__", root)
                .replace("__APP__", context.packageName)

            if (!ScriptIo.write(script, content, "755")) return false

            ScriptIo.touch(flag)
            ScriptIo.launchDetached(script)
            Thread.sleep(1200)

            val ok = isRunning(context)
            AppLogger.i(TAG, "start -> running=$ok root=${ScriptIo.hasRoot()}")
            ok
        }.getOrElse {
            AppLogger.e(TAG, "start 异常: " + it.message)
            false
        }
    }

    fun stop(context: Context) {
        runCatching {
            ScriptIo.remove(flag)
            val pid = ScriptIo.readFile(lockFile, 1).trim().toIntOrNull()
            if (pid != null && pid > 0) ScriptIo.killPid(pid)
            ScriptIo.remove(lockFile)
            ScriptIo.killByPath(script)
        }
        AppLogger.i(TAG, "已停止")
    }

    fun readLog(maxLines: Int = 60): String = ScriptIo.readFile(log, maxLines)
}
