package mio.lock.kill.core.rescue

import android.content.Context

object RescueDaemonScript {

    fun build(context: Context): String {
        val pkg = context.packageName
        val dir = "/data/local/tmp/mio_lock_kill/rescue"

        return """
#!/system/bin/sh

DIR="$dir"
FLAG="${'$'}DIR/rescue.flag"
LOG="${'$'}DIR/rescue.log"
SELF_PKG="$pkg"

if [ "${'$'}1" != "__daemon__" ]; then
    mkdir -p "${'$'}DIR"
    chmod 777 "${'$'}DIR" 2>/dev/null
    /system/bin/setsid /system/bin/sh "${'$'}0" __daemon__ </dev/null >/dev/null 2>&1 &
    exit 0
fi

log() { echo "[${'$'}(date '+%Y-%m-%d %H:%M:%S')] ${'$'}1" >> "${'$'}LOG"; }

> "${'$'}LOG"
log "===== 救援监听启动 pid=${'$'}${'$'} ppid=${'$'}PPID ====="

COUNT=0
LAST_TS=0

while [ -f "${'$'}FLAG" ]; do
    timeout 3 getevent -l 2>/dev/null | while read -r line; do
        [ ! -f "${'$'}FLAG" ] && exit 0

        matched=0
        case "${'$'}line" in
            *KEY_VOLUMEUP*DOWN*) matched=1 ;;
        esac
        [ "${'$'}matched" != "1" ] && continue

        NOW=${'$'}(date +%s)
        [ $((NOW - LAST_TS)) -gt 3 ] && COUNT=0
        COUNT=$((COUNT + 1))
        LAST_TS=${'$'}NOW

        if [ "${'$'}COUNT" -ge 5 ]; then
            COUNT=0
            log "TRIGGERED 音量上键x5"

            pm enable "${'$'}SELF_PKG" >/dev/null 2>&1
            pm unsuspend --user 0 "${'$'}SELF_PKG" >/dev/null 2>&1
            pm unhide "${'$'}SELF_PKG" >/dev/null 2>&1
            log "已解冻自身"

            am broadcast -a mio.lock.kill.RESCUE_TRIGGER -p "${'$'}SELF_PKG" --receiver-foreground >/dev/null 2>&1
            log "已发送救援广播"
        fi
    done
done

log "===== 救援监听退出 ====="
"""
    }
}
