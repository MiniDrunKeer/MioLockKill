package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 救援监听（脚本侧）。
 *
 * 次数 / 方向 / 冷却 全部来自 [RescueSettings]，
 * 改完调 reconfigure() 重启脚本即可生效。
 */
object ProtectRescue {

    private const val TAG = "ProtectRescue"
    private const val ADMIN_CLASS = "mio.lock.kill.admin.DaReceiver"

    val root: String get() = ProtectPaths.root + "/rescue"
    val script: String get() = root + "/sh/rescue.sh"
    val flag: String get() = root + "/rescue.flag"
    val log: String get() = root + "/rescue.log"
    val pidFile: String get() = root + "/rescue.pid"
    val lockFile: String get() = root + "/rescue.lock"
    val white: String get() = ProtectPaths.root + "/guard/white.txt"

    fun hasPrivilege(): Boolean = FreezeAbility.hasShell()

    fun isRunning(context: Context): Boolean = ScriptIo.aliveByLock(lockFile)

    fun start(context: Context): Boolean {
        if (!hasPrivilege()) {
            AppLogger.w(TAG, "无 Shell 通道，无法启动救援监听")
            return false
        }
        if (isRunning(context)) {
            AppLogger.i(TAG, "已在运行，跳过")
            return true
        }

        return runCatching {
            ScriptIo.ensureDir(ProtectPaths.root)
            ScriptIo.ensureDir(root)
            ScriptIo.remove(lockFile)

            val content = ProtectRescueGen.raw()
                .replace("__PKG__", context.packageName)
                .replace("__ADMIN__", context.packageName + "/" + ADMIN_CLASS)
                .replace("__FLAG__", flag)
                .replace("__LOG__", log)
                .replace("__RUN__", root)
                .replace("__PID__", pidFile)
                .replace("__LOCK__", lockFile)
                .replace("__WHITE__", white)
                .replace("__NEEDED__", RescueSettings.neededClicks(context).toString())
                .replace("__GAP__", RescueSettings.gapSeconds(context).toString())
                .replace("__COOLDOWN__", RescueSettings.cooldownSeconds(context).toString())
                .replace("__KEYMODE__", RescueSettings.keyMode(context).id)

            if (!ScriptIo.write(script, content, "755")) {
                AppLogger.e(TAG, "脚本写入失败")
                return false
            }

            ScriptIo.touch(flag)
            ScriptIo.launchDetached(script)
            Thread.sleep(1200)

            val ok = isRunning(context)
            AppLogger.i(TAG, "start -> running=$ok ${RescueSettings.summary(context)}")
            if (!ok) AppLogger.e(TAG, "启动失败:\n" + ScriptIo.readFile(log, 10))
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
            AppLogger.i(TAG, "stop")
        }
    }

    fun restart(context: Context): Boolean {
        stop(context)
        Thread.sleep(350)
        return start(context)
    }

    /** 设置改动后调用：在跑就重启让新参数生效 */
    fun reconfigure(context: Context) {
        if (isRunning(context)) {
            AppLogger.i(TAG, "参数变更，重启救援监听")
            restart(context)
        }
    }

    fun readLog(maxLines: Int = 80): String = ScriptIo.readFile(log, maxLines)
}
