#!/system/bin/sh

if [ "$1" != "__daemon__" ]; then
    mkdir -p "__DAEMON_DIR__" 2>/dev/null
    chmod 777 "__DAEMON_DIR__" 2>/dev/null
    setsid sh "$0" __daemon__ </dev/null >/dev/null 2>&1 &
    exit 0
fi

mkdir -p "__DAEMON_DIR__"
chmod 771 "__DAEMON_DIR__" 2>/dev/null

MARK="__SCRIPT_MARK__"
FLAG="__FLAG_FILE__"
CONF="__CONF_FILE__"
LOG="__LOG_FILE__"
LOCK_FILE="__LOCK_FILE_PATH__"
PGID_FILE="__DAEMON_DIR__/${MARK}.pgid"
PM_UID_CACHE="__DAEMON_DIR__/pm_uid_cache.txt"
SETTINGS_HASH_FILE="__DAEMON_DIR__/settings_hash.txt"
SETTINGS_BASELINE="__DAEMON_DIR__/settings_baseline.txt"
APP_ACTION="mio.lock.kill.BLOCK_EFFECT"
RESTART_ACTION="mio.lock.kill.RESTART_KEEPALIVE"
SAFE_MODE_ACTION="mio.lock.kill.TOGGLE_SAFE_MODE"
SELF_HARD="mio.lock.kill"

WATCHED_KEYS="secure/double_tap_to_wake secure/wake_gesture_enabled secure/pickup_gesture secure/doze_trigger_sensor secure/doze_pulse_on_pick_up secure/doze_pulse_on_double_tap secure/tap_gesture secure/volume_key_control secure/haptic_feedback_enabled system/accelerometer_rotation system/master_monitor_alert secure/accessibility_enabled secure/enabled_accessibility_services global/adb_enabled global/development_settings_enabled secure/power_button_instantly_locks"

log() { echo "[$(date '+%Y-%m-%d %H:%M:%S')] [$MARK] $1" >> "$LOG"; }

echo "$$" > "$PGID_FILE"
chmod 644 "$PGID_FILE" 2>/dev/null

> "$LOG"
log "DAEMON START pid=$$ pgid=$(ps -o PGID= -p $$ | tr -d ' ')"

if [ -f "$CONF" ]; then
    . "$CONF"
    log "配置加载 SELF_PKG=$SELF_PKG MODE=$MODE PKG=$PROTECTED_PKG ACTIONS=$ACTIONS"
else
    log "配置不存在: $CONF"
    exit 1
fi

settings_hash() {
    h1=$(settings list secure 2>/dev/null | sort | md5sum | awk '{print $1}')
    h2=$(settings list system 2>/dev/null | sort | md5sum | awk '{print $1}')
    h3=$(settings list global 2>/dev/null | sort | md5sum | awk '{print $1}')
    echo "$h1:$h2:$h3"
}

init_settings_baseline() {
    settings_hash > "$SETTINGS_HASH_FILE"
    > "$SETTINGS_BASELINE"
    for k in $WATCHED_KEYS; do
        ns=${k%%/*}
        key=${k#*/}
        v=$(settings get $ns $key 2>/dev/null)
        echo "${k}=${v}" >> "$SETTINGS_BASELINE"
    done
    chmod 644 "$SETTINGS_HASH_FILE" "$SETTINGS_BASELINE" 2>/dev/null
    log "settings baseline 初始化完成"
}

check_settings() {
    cur=$(settings_hash)
    saved=$(cat "$SETTINGS_HASH_FILE" 2>/dev/null)
    [ "$cur" = "$saved" ] && return

    changed=0
    while IFS= read -r line; do
        [ -z "$line" ] && continue
        k=${line%%=*}
        old=${line#*=}
        ns=${k%%/*}
        key=${k#*/}
        v=$(settings get $ns $key 2>/dev/null)
        if [ "$v" != "$old" ]; then
            log "settings 被改: $k"
            settings put $ns $key "$old"
            changed=1
        fi
    done < "$SETTINGS_BASELINE"

    settings_hash > "$SETTINGS_HASH_FILE"

    if [ "$changed" = "1" ]; then
        am broadcast -a "$RESTART_ACTION" -p "$SELF_PKG" --receiver-foreground >/dev/null 2>&1
    fi
}

if [ ! -f "$SETTINGS_HASH_FILE" ] || [ ! -f "$SETTINGS_BASELINE" ]; then
    init_settings_baseline
fi

is_whitelisted() {
    app="$1"
    [ -z "$app" ] && return 0
    case ":$WHITELIST:" in
        *":$app:"*) return 0 ;;
    esac
    return 1
}

refresh_pm_cache() {
    pm list packages -U > "$PM_UID_CACHE" 2>/dev/null
}

get_app_uid() {
    app="$1"
    [ ! -f "$PM_UID_CACHE" ] && refresh_pm_cache
    uid=$(grep "^package:${app} uid:" "$PM_UID_CACHE" 2>/dev/null | head -1 | sed 's/.*uid://' | tr -d '\n\r ')
    echo "$uid"
}

kill_proc() {
    app="$1"
    [ -z "$app" ] && return

    app_uid=$(get_app_uid "$app")
    [ -z "$app_uid" ] && { log "kill_proc: $app uid 未知"; return; }

    pids=$(ps -A -o PID,UID 2>/dev/null | awk -v u="$app_uid" 'NR>1 && $2==u {print $1}')
    [ -z "$pids" ] && return

    for pid in $pids; do
        kill -9 "$pid" 2>/dev/null
    done
    log "kill_proc: $app (uid=$app_uid) killed: $pids"
}

block_one() {
    app="$1"
    [ -z "$app" ] && return 1
    [ "$app" = "$SELF_PKG" ] && return 1
    [ "$app" = "$SELF_HARD" ] && return 1

    for action in $(echo "$ACTIONS" | tr ',' ' '); do
        case "$action" in
            force_stop|disable)
                END_TIME=$(( $(date +%s) + 1 ))
                while [ $(date +%s) -lt "$END_TIME" ]; do
                    kill_proc "$app"
                    am force-stop "$app" >/dev/null 2>&1
                    sleep 0.2
                done
                kill_proc "$app"
                ;;
            freeze)
                pm disable-user --user 0 "$app" >/dev/null 2>&1
                kill_proc "$app"
                ;;
            suspend)
                pm suspend --user 0 "$app" >/dev/null 2>&1
                kill_proc "$app"
                ;;
            delete)
                pm uninstall "$app" >/dev/null 2>&1
                ;;
            safe_mode)
                ;;
        esac
    done
    return 0
}

restore_self() {
    pm enable "$SELF_PKG" >/dev/null 2>&1
    pm unsuspend --user 0 "$SELF_PKG" >/dev/null 2>&1
    pm unhide "$SELF_PKG" >/dev/null 2>&1
}

do_trigger() {
    NOW_MS=$(date +%s%3N 2>/dev/null)
    case "$NOW_MS" in
        *N*|"") NOW_MS=$(( $(date +%s) * 1000 )) ;;
    esac

    if [ -f "$LOCK_FILE" ]; then
        LAST_MS=$(cat "$LOCK_FILE" 2>/dev/null | tr -d '\n')
        if [ -n "$LAST_MS" ]; then
            DIFF=$((NOW_MS - LAST_MS))
            [ "$DIFF" -lt 800 ] && return
        fi
    fi
    echo "$NOW_MS" > "$LOCK_FILE" 2>/dev/null

    log "TRIGGERED"

    [ -f "$CONF" ] && . "$CONF"

    case ",$ACTIONS," in
        *",safe_mode,"*)
            am broadcast -a "$SAFE_MODE_ACTION" -p "$SELF_PKG" --receiver-foreground >/dev/null 2>&1
            ;;
    esac

    effect_type="disable"
    case ",$ACTIONS," in
        *",delete,"*)     effect_type="delete" ;;
        *",force_stop,"*) effect_type="disable" ;;
        *",disable,"*)    effect_type="disable" ;;
        *",freeze,"*)     effect_type="disable" ;;
        *",suspend,"*)    effect_type="disable" ;;
    esac
    am broadcast \
        -a "$APP_ACTION" \
        -p "$SELF_PKG" \
        --es type "$effect_type" \
        --ei count 0 \
        --es pkg "" \
        --receiver-foreground \
        >/dev/null 2>&1

    refresh_pm_cache

    if [ "$MODE" = "full" ]; then
        for app in $(pm list packages -3 2>/dev/null | sed 's/package://'); do
            [ -z "$app" ] && continue
            [ "$app" = "$SELF_PKG" ] && continue
            [ "$app" = "$SELF_HARD" ] && continue
            is_whitelisted "$app" && continue
            block_one "$app"
        done
    else
        if [ -n "$PROTECTED_PKG" ] && ! is_whitelisted "$PROTECTED_PKG"; then
            block_one "$PROTECTED_PKG"
        fi
    fi

    app_pid=$(pidof "$SELF_PKG" 2>/dev/null)
    if [ -z "$app_pid" ]; then
        am broadcast -a "$RESTART_ACTION" -p "$SELF_PKG" --receiver-foreground >/dev/null 2>&1
    fi
}

(
    while [ -f "$FLAG" ]; do
        timeout 5 getevent -l 2>/dev/null | while read -r line; do
            [ ! -f "$FLAG" ] && exit 0

            matched=0
            case "$line" in
                *KEY_VOLUMEUP*DOWN*)
                    case ",$TRIGGER_MODES," in
                        *",volume_up,"*|*",any_volume,"*) matched=1 ;;
                    esac
                    ;;
                *KEY_VOLUMEDOWN*DOWN*)
                    case ",$TRIGGER_MODES," in
                        *",volume_down,"*|*",any_volume,"*) matched=1 ;;
                    esac
                    ;;
            esac
            [ "$matched" != "1" ] && continue

            now=$(date +%s)
            [ $((now - last_ts)) -gt 3 ] && count=0
            count=$((count + 1))
            last_ts=$now

            if [ "$count" -ge "$CLICK_COUNT" ]; then
                count=0
                do_trigger
            fi
        done
    done
) &
GETEVENT_PID=$!

LOOP_COUNT=0
while true; do
    LOOP_COUNT=$((LOOP_COUNT + 1))

    # 每 3 次循环（约 1 秒）检查 AutoDetectService，不在就拉起
    if [ $((LOOP_COUNT % 3)) -eq 0 ]; then
        if ! dumpsys activity services "$SELF_PKG" 2>/dev/null | grep -q "AutoDetectService"; then
            am start -n "${SELF_PKG}/.MainActivity" >/dev/null 2>&1
            sleep 1
            am start-foreground-service -n "${SELF_PKG}/${SELF_PKG}.core.autodetect.AutoDetectService" >/dev/null 2>&1
            log "AutoDetectService 不在，已拉起"
        fi
    fi

    if [ ! -f "$FLAG" ]; then
        kill -9 $GETEVENT_PID 2>/dev/null
        pkill -9 -P $GETEVENT_PID 2>/dev/null
        pkill -9 -f "getevent -l" 2>/dev/null
        log "DAEMON EXIT"
        exit 0
    fi


    if [ $((LOOP_COUNT % 10)) -eq 0 ]; then
        check_settings
    fi

    if [ $((LOOP_COUNT % 60)) -eq 0 ]; then
        restore_self
    fi

    if [ $((LOOP_COUNT % 30)) -eq 0 ]; then
        pid=$(pidof "$SELF_PKG" 2>/dev/null)
        if [ -z "$pid" ]; then
            am broadcast -a "$RESTART_ACTION" -p "$SELF_PKG" --receiver-foreground >/dev/null 2>&1
        fi
    fi

    sleep 0.3
done
