package mio.lock.kill.core.keepalive

import android.content.Context
import java.io.File

object KeepAliveDaemonScript {

    fun build(
        context: Context,
        scope: KeepAliveManager.Scope,
        flagFile: File,
        configFile: File
    ): String {
        val raw = context.assets.open("keep_alive_daemon.sh")
            .bufferedReader()
            .use { it.readText() }

        val mark = KeepAliveManager.scriptMark(scope)
        val daemonDir = DaemonPaths.dir(context)
        val logPath = DaemonPaths.keepAliveLog(context, scope.id)
        val lockPath = DaemonPaths.triggerLock(context)

        return raw
            .replace("__DAEMON_DIR__", daemonDir)
            .replace("__SCRIPT_MARK__", mark)
            .replace("__FLAG_FILE__", flagFile.absolutePath)
            .replace("__CONF_FILE__", configFile.absolutePath)
            .replace("__LOG_FILE__", logPath)
            .replace("__LOCK_FILE_PATH__", lockPath)
    }
}