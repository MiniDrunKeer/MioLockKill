package mio.lock.kill.core.safemode

import android.content.Context
import mio.lock.kill.core.keepalive.DaemonPaths

object FakeSafeModeDaemonScript {

    fun build(context: Context): String {
        val self = context.packageName
        val daemonDir = DaemonPaths.dir(context)
        val fakeFlag = DaemonPaths.fakeSafeModeFlag(context)
        val fakeLog = DaemonPaths.fakeSafeModeLog(context)
        val keepAliveConf = DaemonPaths.keepAliveConf(context, "protect")

        return """
#!/system/bin/sh

if [ "${'$'}1" != "__daemon__" ]; then
    setsid sh "${'$'}0" __daemon__ </dev/null >/dev/null 2>&1 &
    sleep 0.5
    exit 0
fi

mkdir -p "$daemonDir"
chmod 771 "$daemonDir" 2>/dev/null

FLAG="$fakeFlag"
LOG="$fakeLog"
CONF="$keepAliveConf"
SELF_PKG="$self"

log() { echo "[${'$'}(date '+%Y-%m-%d %H:%M:%S')] ${'$'}1" >> "${'$'}LOG"; }

> "${'$'}LOG"
log "===== 伪安全模式启动 pid=${'$'}${'$'} ====="

WHITELIST=""
if [ -f "${'$'}CONF" ]; then
    . "${'$'}CONF"
    WHITELIST="${'$'}WHITELIST:${'$'}SELF_PKG"
fi
log "白名单: ${'$'}WHITELIST"

while [ -f "${'$'}FLAG" ]; do
    pm list packages -3 2>/dev/null | sed 's/package://' | while read -r app; do
        [ -z "${'$'}app" ] && continue
        [ "${'$'}app" = "${'$'}SELF_PKG" ] && continue

        case ":${'$'}WHITELIST:" in
            *":${'$'}app:"*) continue ;;
        esac

        PIDS=${'$'}(pidof "${'$'}app" 2>/dev/null)
        if [ -n "${'$'}PIDS" ]; then
            log "🔨 [兜底] 击杀: ${'$'}app (pids=${'$'}PIDS)"
            ( am force-stop "${'$'}app" >/dev/null 2>&1 ) &
            kill -9 ${'$'}PIDS 2>/dev/null &
        fi
    done

    sleep 0.5
done

log "===== 伪安全模式退出 ====="
"""
    }
}