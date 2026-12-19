#!/system/bin/sh
# 一键恢复：解冻(enable) + 解隐藏(unhide) + 解挂起(unsuspend)
# 适配 MT 管理器 / mksh，ColorOS 兼容（优化版，无兜底）

TMP1=/data/local/tmp/_all_apps.txt
TMP2=/data/local/tmp/_normal_apps.txt
TMP3=/data/local/tmp/_hidden_apps.txt
TMP4=/data/local/tmp/_dumpsys.txt

# ---------- 1. 禁用应用 ----------
disabled_apps=$(pm list packages -d 2>/dev/null | cut -d: -f2 | tr -d '\r' | grep -vE "Unknown|option|Error" | sort)

# ---------- 2. 隐藏应用 ----------
pm list packages -u 2>/dev/null | cut -d: -f2 | tr -d '\r' | sort > "$TMP1"
pm list packages    2>/dev/null | cut -d: -f2 | tr -d '\r' | sort > "$TMP2"
if command -v comm >/dev/null 2>&1; then
    comm -23 "$TMP1" "$TMP2" > "$TMP3"
else
    > "$TMP3"
    while read -r p; do
        grep -qx "$p" "$TMP2" || echo "$p" >> "$TMP3"
    done < "$TMP1"
fi
hidden_apps=$(cat "$TMP3")

# ---------- 3. 挂起应用（一次 dumpsys + awk 批量提取） ----------
dumpsys package 2>/dev/null > "$TMP4"
suspended_apps=$(awk '
    /^  Package \[/ { pkg=$2; gsub(/[\[\]]/,"",pkg) }
    /suspended=true/ { if (pkg!="") print pkg }
' "$TMP4" | sort -u)

# ---------- 工具函数 ----------
is_protected() {
    case "$1" in
        android|com.android.systemui|com.android.settings|com.google.android.gms|\
        com.android.providers.settings|com.android.phone|com.android.shell|\
        com.android.launcher*|com.miui.home|com.huawei.android.launcher|\
        com.oplus.launcher|com.coloros.launcher)
            return 0 ;;
        *) return 1 ;;
    esac
}

run_cmd() {
    pkg="$1"; cmd="$2"
    case "$pkg" in
        ""|Unknown|option|Error*|*" "*) return ;;
    esac
    is_protected "$pkg" && return
    pm "$cmd" --user 0 "$pkg" 2>/dev/null
}

# 挂起解除专用：ColorOS 上可能需要 root(0) 和 shell(2000) 两个作用域都尝试
run_unsuspend() {
    pkg="$1"
    case "$pkg" in
        ""|Unknown|option|Error*|*" "*) return ;;
    esac
    is_protected "$pkg" && return

    # 已是 root 时直接跑；否则依次尝试 2000 和直接调用
    if [ "$(id -u 2>/dev/null)" = "0" ]; then
        pm unsuspend --user 0 "$pkg" >/dev/null 2>&1
    else
        su 2000 pm unsuspend --user 0 "$pkg" >/dev/null 2>&1
        pm unsuspend --user 0 "$pkg" >/dev/null 2>&1
    fi
}

# ---------- 执行 ----------
[ -n "$disabled_apps" ]  && for app in $disabled_apps;  do run_cmd "$app" "enable";    done
[ -n "$hidden_apps" ]    && for app in $hidden_apps;    do run_cmd "$app" "unhide";    done
[ -n "$suspended_apps" ] && for app in $suspended_apps; do run_unsuspend "$app";       done

# ---------- 清理 ----------
rm -f "$TMP1" "$TMP2" "$TMP3" "$TMP4"