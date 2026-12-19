package mio.lock.kill.core.quarantine

import android.content.Context
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.io.File

object QuarantineDaemon {
    private const val TAG = "QuarantineDaemon"
    private const val DAEMON_NAME = "quarantine_daemon.sh"

    private fun dir(c: Context) = File("/data/local/tmp/mio_lock_kill/quarantine").apply { if (!exists()) mkdirs() }
    private fun flag(c: Context) = File(dir(c), "quarantine.flag")
    private fun log(c: Context) = File(dir(c), "quarantine.log")
    private fun pkg(c: Context) = File(dir(c), "packages.txt")
    private fun script(c: Context) = File("/data/local/tmp/mio_lock_kill", DAEMON_NAME)

    @JvmStatic fun start(context: Context) {
        val list = QuarantineStore.load(context).map { it.packageName }
        if (list.isEmpty()) { AppLogger.w(TAG, "隔离列表为空"); stop(context); return }
        script(context).writeText(build(context)); script(context).setExecutable(true)
        pkg(context).writeText(list.joinToString("\n")); flag(context).writeText("")
        if (isRunning(context)) return
        ShizukuCommandRunner.execute("sh ${script(context).absolutePath}")
        AppLogger.i(TAG, "daemon 已启动，监控 ${list.size} 个")
    }

    @JvmStatic fun stop(context: Context) {
        if (flag(context).exists()) flag(context).delete()
        ShizukuCommandRunner.execute("pkill -f ${script(context).absolutePath} 2>/dev/null; true")
    }

    @JvmStatic fun updateList(context: Context) {
        val list = QuarantineStore.load(context).map { it.packageName }
        if (list.isEmpty()) { stop(context); return }
        pkg(context).writeText(list.joinToString("\n"))
        if (!flag(context).exists()) flag(context).writeText("")
        if (!isRunning(context)) start(context)
    }

    @JvmStatic fun isRunning(context: Context): Boolean {
        return try {
            val out = ShizukuCommandRunner.execute("pgrep -f '${script(context).absolutePath}' 2>/dev/null")
            !out.isNullOrBlank()
        } catch (e: Exception) { false }
    }

    fun readLog(context: Context) = log(context).takeIf { it.exists() }?.readText() ?: ""

    private fun build(context: Context): String {
        val d = dir(context).absolutePath; val f = flag(context).absolutePath
        val l = log(context).absolutePath; val p = pkg(context).absolutePath
        return """
#!/system/bin/sh
DIR="$d"; FLAG="$f"; LOG="$l"; PKG_FILE="$p"
if [ "${'$'}1" != "__daemon__" ]; then
    mkdir -p "${'$'}DIR"; chmod 771 "${'$'}DIR" 2>/dev/null
    setsid sh "${'$'}0" __daemon__ </dev/null >/dev/null 2>&1 &
    exit 0
fi
log() { echo "[${'$'}(date '+%Y-%m-%d %H:%M:%S')] ${'$'}1" >> "${'$'}LOG"; }
> "${'$'}LOG"
log "===== 隔离区压制启动 pid=${'$'}${'$'} ppid=${'$'}PPID ====="
while [ -f "${'$'}FLAG" ]; do
    if [ -f "${'$'}PKG_FILE" ]; then
        while IFS= read -r app; do
            [ -z "${'$'}app" ] && continue
            am force-stop "${'$'}app" >/dev/null 2>&1
            STATE=${'$'}(dumpsys package "${'$'}app" 2>/dev/null | grep -E 'enabled=' | head -n1)
            case "${'$'}STATE" in
                *enabled=true*|*enabled=1*|*enabled=default*)
                    log "重新冻结: ${'$'}app"
                    pm disable-user --user 0 "${'$'}app" >/dev/null 2>&1
                    ;;
            esac
        done < "${'$'}PKG_FILE"
    fi
    sleep 0.8
done
log "===== 隔离区压制退出 ====="
"""
    }
}
