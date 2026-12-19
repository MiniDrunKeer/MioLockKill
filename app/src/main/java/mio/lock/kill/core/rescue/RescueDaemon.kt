package mio.lock.kill.core.rescue

import android.content.Context
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.io.File

object RescueDaemon {

    private const val TAG = "RescueDaemon"
    private const val SCRIPT_PATH = "/data/local/tmp/mio_lock_kill/rescue_daemon.sh"
    private const val DIR_PATH = "/data/local/tmp/mio_lock_kill/rescue"
    private const val FLAG_PATH = "$DIR_PATH/rescue.flag"

    private fun log() = File(DIR_PATH, "rescue.log")

    @JvmStatic
    fun start(context: Context): Boolean {
        try {
            AppLogger.i(TAG, "[1] 开始启动")

            val mkdirOut = ShizukuCommandRunner.execute("mkdir -p $DIR_PATH; chmod 777 $DIR_PATH 2>/dev/null; echo done")
            AppLogger.i(TAG, "[2] mkdir 输出: ${mkdirOut ?: "(null)"}")

            val scriptContent = RescueDaemonScript.build(context)
            AppLogger.i(TAG, "[3] 脚本长度: ${scriptContent.length}")

            val b64 = android.util.Base64.encodeToString(
                scriptContent.toByteArray(Charsets.UTF_8),
                android.util.Base64.NO_WRAP
            )
            val writeOut = ShizukuCommandRunner.execute(
                "echo '$b64' | base64 -d > $SCRIPT_PATH && chmod 755 $SCRIPT_PATH && ls -l $SCRIPT_PATH"
            )
            AppLogger.i(TAG, "[4] 写脚本输出: ${writeOut ?: "(null)"}")

            val flagOut = ShizukuCommandRunner.execute(
                "echo '' > $FLAG_PATH; chmod 666 $FLAG_PATH 2>/dev/null; ls -l $FLAG_PATH"
            )
            AppLogger.i(TAG, "[5] 写 flag 输出: ${flagOut ?: "(null)"}")

            val running = isRunning(context)
            AppLogger.i(TAG, "[6] isRunning 检查: $running")
            if (running) {
                AppLogger.i(TAG, "救援 daemon 已在运行")
                return true
            }

            AppLogger.i(TAG, "[7] 准备执行: /system/bin/sh $SCRIPT_PATH")
            val startOut = ShizukuCommandRunner.execute("/system/bin/sh $SCRIPT_PATH")
            AppLogger.i(TAG, "[8] start 输出: ${startOut ?: "(null)"}")

            Thread.sleep(800)
            val ok = isRunning(context)
            AppLogger.i(TAG, "[9] 启动后 isRunning: $ok")
            return ok
        } catch (e: Exception) {
            AppLogger.e(TAG, "启动异常: ${e.javaClass.simpleName}: ${e.message}")
            return false
        }
    }

    @JvmStatic
    fun stop(context: Context) {
        ShizukuCommandRunner.execute(
            "rm -f $FLAG_PATH 2>/dev/null; " +
            "ps -A -o PID,ARGS 2>/dev/null | grep '$SCRIPT_PATH __daemon__' | grep -v grep | awk '{print \$1}' | while read p; do kill -9 \$p 2>/dev/null; done; " +
            "sleep 0.3; " +
            "ps -A -o PID,ARGS 2>/dev/null | grep '$SCRIPT_PATH __daemon__' | grep -v grep | awk '{print \$1}' | while read p; do kill -9 \$p 2>/dev/null; done; " +
            "true"
        )
        try { Thread.sleep(500) } catch (_: InterruptedException) {}
        AppLogger.i(TAG, "救援 daemon 已停止")
    }

    @JvmStatic
    fun isRunning(context: Context): Boolean {
        return try {
            val out = ShizukuCommandRunner.execute(
                "ps -A -o PID,ARGS 2>/dev/null | grep '$SCRIPT_PATH __daemon__' | grep -v grep | awk '{print \$1}'"
            )
            AppLogger.i(TAG, "ps 查 daemon: ${out ?: "(null)"}")
            !out.isNullOrBlank()
        } catch (e: Exception) {
            false
        }
    }

    fun readLog(context: Context): String {
        val f = log()
        return if (f.exists()) f.readText() else ""
    }
}
