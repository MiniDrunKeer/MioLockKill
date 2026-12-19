package mio.lock.kill.core.guard

/**
 * 自愈守护脚本 - 配置与工具函数部分。
 *
 * 设计要点（相比原实时解冻）：
 *  1. 低频轮询：空闲 1s 一次，异常时才切到 0.1s
 *  2. 分级处置：首次仅 force-stop，窗口内再犯才卸载
 *  3. 只打第三方：永不处置系统应用与桌面
 *  4. 多实例：同时跑 2 个守护进程互为备份
 *  5. 独立看门狗：守护挂掉会被拉起
 *  6. 白名单：命中白名单的包永不处置
 */
object GuardConfig {

    const val STATE_OK = "OK"
    const val STATE_DISABLED = "DISABLED"
    const val STATE_SUSPENDED = "SUSPENDED"
    const val STATE_GONE = "GONE"
    const val STATE_A11Y_OFF = "A11Y_OFF"
    const val STATE_A11Y_LOST = "A11Y_LOST"

    /** 守护脚本与日志位置 */
    const val DIR = "/data/local/tmp"
    const val LOG_FILE = "$DIR/.mio_guard.log"
    const val WHITELIST_FILE = "$DIR/.mio_white.txt"
    const val BACKUP_APK = "$DIR/.mio_backup.apk"

    data class Params(
        val packageName: String,
        val accessibilityComponent: String,
        val autoUninstall: Boolean = true,
        val strikeWindowSec: Int = 30,
        val mainScript: String
    ) {
        fun toShellVars(): String = buildString {
            appendLine("PKG=\"$packageName\"")
            appendLine("A11Y=\"$accessibilityComponent\"")
            appendLine("LOG=\"$LOG_FILE\"")
            appendLine("WHITE=\"$WHITELIST_FILE\"")
            appendLine("BAK=\"$BACKUP_APK\"")
            appendLine("AUTO_UNINSTALL=${if (autoUninstall) 1 else 0}")
            appendLine("STRIKE_WINDOW=$strikeWindowSec")
        }
    }

    /** 公共工具函数 */
    val UTILS: String = """
|# ---------- 工具函数 ----------
|logline() { echo "[${'$'}(date +%s)] ${'$'}*" >> "${'$'}LOG"; }
|
|# 需要保护/不可处置的包
|is_protected() {
|  p="${'$'}1"
|  [ -z "${'$'}p" ] && return 0
|  [ "${'$'}p" = "${'$'}PKG" ] && return 0
|  case "${'$'}p" in
|    android|com.android.systemui|com.android.settings|com.android.phone) return 0 ;;
|    com.android.providers.*|com.google.android.*) return 0 ;;
|    com.oplus.*|com.coloros.*|com.heytap.*|com.oppo.*) return 0 ;;
|    com.miui.*|com.xiaomi.*|com.hihonor.*|com.huawei.*|com.oneplus.*) return 0 ;;
|    moe.shizuku.*|bin.mt.plus|com.termux) return 0 ;;
|  esac
|  return 1
|}
|
|# 判断是否桌面启动器
|is_launcher() {
|  p="${'$'}1"
|  [ -z "${'$'}p" ] && return 1
|  n=${'$'}(cmd package query-activities -a android.intent.action.MAIN \
|        -c android.intent.category.HOME 2>/dev/null | grep -c "${'$'}p/")
|  [ "${'$'}n" -gt 0 ] && return 0
|  return 1
|}
|
|# 白名单判断
|in_whitelist() {
|  p="${'$'}1"
|  [ -z "${'$'}p" ] && return 1
|  [ -f "${'$'}WHITE" ] || return 1
|  grep -qx "${'$'}p" "${'$'}WHITE" 2>/dev/null && return 0
|  return 1
|}
|
|# 杀掉目标应用的所有进程
|kill_daemons() {
|  target="${'$'}1"
|  pids=${'$'}(pidof "${'$'}target" 2>/dev/null)
|  for p in ${'$'}pids; do kill -9 "${'$'}p" >/dev/null 2>&1; done
|  pkill -9 -f "${'$'}target" >/dev/null 2>&1
|  logline "kill_daemons ${'$'}target pids=${'$'}pids"
|}
|
|# 通知 App 层
|notify_app() {
|  t="${'$'}1"; s="${'$'}2"; a="${'$'}3"
|  am broadcast -a mio.lock.kill.GUARD_EVENT \
|    -n "${'$'}PKG/mio.lock.kill.core.guard.GuardEventReceiver" \
|    --es target "${'$'}t" --es state "${'$'}s" --es action "${'$'}a" >/dev/null 2>&1
|}
|""".trimMargin()
}
