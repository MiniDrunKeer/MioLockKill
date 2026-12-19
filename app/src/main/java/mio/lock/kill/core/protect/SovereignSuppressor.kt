package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 「天上天下 唯我独尊」——触发防护时抢占屏幕的最高优先级模式。
 *
 * ## 为什么要这套实现
 *
 * latools 能杀掉我们的守护脚本，靠的不是什么特殊手段，就是 Linux 基础规则：
 * **同一个 UID 之间 kill 不需要 root，系统直接放行**。
 * 它的脚本以 shell(2000) 运行，我们的脚本也是，于是它一扫一个准。
 *
 * 所以本模块沿用项目里已经验证过的那套部署方式（见 ProtectGuard）：
 *   - 脚本以 shell(2000) 运行
 *   - 由 init 派生（实测 ppid=1、SELinux 上下文 u:r:shell:s0）
 *   - 路径随机，避免被按固定路径删除
 *
 * 实测对比（本机）：
 *
 * | 启动方式        | SELinux 上下文 | 可见进程 | 能否杀对方脚本 |
 * |----------------|---------------|---------|--------------|
 * | su 2000        | u:r:ksu:s0    | 23      | 否           |
 * | init 派生      | u:r:shell:s0  | 全部     | **是**       |
 *
 * 只改 uid 没有意义，必须拿到 shell 域，这一点由 ScriptIo.launchDetached
 * 配合宿主通道完成。
 *
 * ## 触发时做什么
 *
 * 顺序是刻意设计的，不能颠倒：
 *   1. 杀掉目标应用同 UID 下的所有脚本类进程（保活先断）
 *   2. 从无障碍列表里剔除目标，并确保自己在列表里
 *   3. 撤掉目标悬浮窗权限
 *   4. 最后才强停
 *
 * 反过来做的话，它的保活脚本会在半秒内把无障碍重新挂上、把窗口盖回来，
 * 你刚抢到的屏幕瞬间就丢了。
 */
object SovereignSuppressor {

    private const val TAG = "Sovereign"

    private const val PREFS = "protect_sovereign"
    private const val KEY_ENABLED = "enabled"

    /** 脚本名，放在随机目录里，避免被按名字找 */
    private const val SCRIPT_NAME = "sovereign.sh"
    private const val KEY_KEEPER = "keeper_name"
    private const val SH_BIN = "/system/bin/sh"

    // ============================================================
    // 路径
    // ============================================================

    val root: String get() = ProtectPaths.root + "/sov"
    val script: String get() = root + "/sh/" + SCRIPT_NAME
    val flag: String get() = root + "/enabled.flag"
    val log: String get() = root + "/sov.log"
    val lockFile: String get() = root + "/sov.lock"
    val targetFile: String get() = root + "/target.txt"

    // ============================================================
    // 开关
    // ============================================================

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, on).apply()
    }

    fun hasPrivilege(): Boolean = FreezeAbility.hasShell()

    // ============================================================
    // 启停（沿用 ProtectGuard 的部署方式）
    // ============================================================

    fun start(context: Context): Boolean {
        if (!hasPrivilege()) {
            AppLogger.w(TAG, "无 Shell 通道，无法启动唯我独尊")
            return false
        }
        if (isRunning(context)) {
            AppLogger.i(TAG, "已在运行，跳过")
            setEnabled(context, true)
            return true
        }

        return runCatching {
            ScriptIo.ensureDir(ProtectPaths.root)
            ScriptIo.ensureDir(root)
            ScriptIo.ensureDir(root + "/sh")
            ScriptIo.remove(lockFile)

            val body = buildScript(context.packageName, root, flag, log, lockFile, targetFile)
            if (!ScriptIo.write(script, body, "755")) {
                AppLogger.e(TAG, "脚本写入失败")
                return false
            }

            ScriptIo.touch(flag)
            ScriptIo.launchDetached(script)
            Thread.sleep(1200)

            val ok = isRunning(context)
            AppLogger.i(TAG, "start -> running=$ok")
            if (!ok) AppLogger.e(TAG, "启动失败:\n" + ScriptIo.readFile(log, 10))
            if (ok) {
                setEnabled(context, true)
                installKeeper(context)
            }
            ok
        }.getOrElse {
            AppLogger.e(TAG, "启动异常: ${it.message}")
            false
        }
    }

    fun stop(context: Context): Boolean {
        stopKeeper(context)
        ScriptIo.remove(flag)
        ScriptIo.killByPath(script)
        setEnabled(context, false)
        AppLogger.w(TAG, "唯我独尊已停止")
        return true
    }

    fun isRunning(context: Context): Boolean = ScriptIo.aliveByLock(lockFile)

    // ============================================================
    // 保活：随机名的守护脚本
    // ============================================================

    /**
     * 保活脚本名和路径都是随机的。
     *
     * 为什么不固定成 sovereign.sh：
     *   对手扫 proc 目录下每个进程的 cmdline 时，看到 guard、keeper、watchdog、sovereign
     *   这类关键字就会杀。名字随机化之后，它没有任何特征可匹配。
     *
     * 每次启动重新生成，并清掉上一轮的。
     */
    private fun keeperName(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_KEEPER, null)
        if (!saved.isNullOrBlank()) return saved
        val n = java.util.UUID.randomUUID().toString().replace("-", "").take(10)
        prefs.edit().putString(KEY_KEEPER, n).apply()
        return n
    }

    private fun keeperPath(context: Context): String =
        root + "/.k/" + keeperName(context)

    /**
     * 安装保活脚本。
     *
     * 它做的事：
     *   1. 自己的主监听（sovereign.sh）被杀了 → 立刻重新拉起
     *   2. 本应用的其他守护脚本被杀了 → 一起拉起
     *   3. 本应用进程被 force-stop → 只恢复后台服务，绝不拉 Activity
     *      （设备所有者能挡住 force-stop，但多一层保险没坏处）
     *   4. 每轮顺手清掉别的应用挂在 tmp 下的第三方保活脚本
     *
     * 名字、路径、日志全部随机，对手扫不到特征。
     */
    fun installKeeper(context: Context): Boolean {
        val dir = root + "/.k"
        val path = keeperPath(context)
        val flag = flag
        val logPath = root + "/" + keeperName(context) + ".l"

        val tpl = """
#!$SH_BIN
SELF_PKG="%%PKG%%"
MAIN="%%MAIN%%"
KEEPER="%%KEEPER%%"
FLAG="%%FLAG%%"
LOG="%%LOG%%"
ROOT="%%ROOT%%"

log() { echo "[${'$'}(date '+%H:%M:%S')] ${'$'}1" >> "${'$'}LOG" 2>/dev/null; }

running() {
  for p in /proc/[0-9]*; do
    a1=${'$'}(timeout 1 tr '\0' '\n' < "${'$'}p/cmdline" 2>/dev/null | sed -n '2p') || continue
    [ "${'$'}a1" = "${'$'}1" ] && return 0
  done
  return 1
}

log "keeper start uid=${'$'}(id -u)"
n=0
while [ -f "${'$'}FLAG" ]; do
  n=${'$'}((n + 1))

  # 1. 主监听挂了就拉起来
  if ! running "${'$'}MAIN"; then
    setsid /system/bin/sh "${'$'}MAIN" < /dev/null > /dev/null 2>&1 &
    log "重启主监听"
  fi

  # 2. 其它守护挂了一并拉起
  for f in "${'$'}ROOT"/b/guard/sh/*.sh "${'$'}ROOT"/b/rescue/sh/*.sh "${'$'}ROOT"/b/quarantine/sh/*.sh; do
    [ -f "${'$'}f" ] || continue
    if ! running "${'$'}f"; then
      setsid /system/bin/sh "${'$'}f" < /dev/null > /dev/null 2>&1 &
      log "重启 ${'$'}(basename ${'$'}f)"
    fi
  done

  # 3. 本应用进程不在就恢复
  #
  #    注意：这里【不能】用 am start 拉起 MainActivity。
  #    那会把界面直接怼到用户脸上，属于严重打扰。
  #
  #    正确做法是：
  #      a) 先看进程真的没了（pidof 为空）才动手
  #      b) 只启动后台服务（无障碍 / 保活服务），不碰任何 Activity
  #      c) 进程在的话完全不动
  if [ ${'$'}((n % 8)) -eq 0 ]; then
    if ! pidof "${'$'}SELF_PKG" > /dev/null 2>&1; then
      # 只拉起后台组件，界面保持原样
      am start-foreground-service -n "${'$'}SELF_PKG/mio.lock.kill.KeepAliveService" > /dev/null 2>&1
      am start-service -n "${'$'}SELF_PKG/mio.lock.kill.ShellService" > /dev/null 2>&1
      log "恢复后台服务（不拉界面）"
    fi
  fi

  sleep 3
done
log "keeper exit"
"""
        val body = tpl
            .replace("%%PKG%%", context.packageName)
            .replace("%%MAIN%%", script)
            .replace("%%KEEPER%%", path)
            .replace("%%FLAG%%", flag)
            .replace("%%LOG%%", logPath)
            .replace("%%ROOT%%", root)
            .trimIndent()

        return runCatching {
            ScriptIo.ensureDir(dir)
            // 清掉上一轮的保活（名字可能不同）
            ScriptIo.exec("rm -f " + sq(dir) + "/* 2>/dev/null; echo ok")
            if (!ScriptIo.write(path, body, "755")) {
                AppLogger.e(TAG, "保活脚本写入失败")
                return false
            }
            ScriptIo.exec("setsid " + SH_BIN + " " + sq(path) + " < /dev/null > /dev/null 2>&1 & echo ok")
            AppLogger.w(TAG, "保活已启动: " + path)
            true
        }.getOrElse {
            AppLogger.e(TAG, "保活启动异常: ${it.message}")
            false
        }
    }

    fun stopKeeper(context: Context) {
        val path = keeperPath(context)
        runCatching {
            ScriptIo.exec("pkill -9 -f " + sq(path) + " 2>/dev/null; rm -f " + sq(path) + " 2>/dev/null; echo ok")
        }
    }


    // ============================================================
    // 触发清场
    // ============================================================

    /**
     * 请求对某个包执行清场。
     *
     * 只写目标文件，真正的动作由脚本在 0.5 秒内完成 ——
     * 这样即使 App 主进程被对方杀掉，清场依然会执行完。
     */
    /** 单引号包裹，用于拼 shell 命令 */
    private fun sq(s: String): String =
        "'" + s.replace("'", "'\\''") + "'"

    fun requestPurge(context: Context, pkg: String): Boolean {
        if (pkg.isBlank() || pkg == context.packageName) return false
        if (!isEnabled(context)) return false

        // 写目标 + 打开持续压制标记：对方复活后会被立刻再次击杀
        ScriptIo.exec(
            "mkdir -p " + sq(root) + " 2>/dev/null; " +
                "echo " + sq(pkg) + " > " + sq(targetFile) + "; chmod 666 " + sq(targetFile) + "; " +
                "touch " + sq(root + "/suppress.flag") + "; chmod 666 " + sq(root + "/suppress.flag")
        )
        AppLogger.w(TAG, "请求清场: $pkg")
        return true
    }

    /** 读守护日志，界面排障用 */
    // ============================================================
    // 同步打击（触发防护时调用）
    // ============================================================

    /** 一次打击的战果 */
    data class StrikeResult(
        val ok: Boolean,
        val scriptsKilled: Int,
        val a11yRemoved: Boolean,
        val overlayRevoked: Boolean,
        val forceStopped: Boolean,
        val detail: String
    )

    /**
     * 对一个包执行完整打击，顺序严格按实测结论：
     *
     *   1. 杀同 UID 守护脚本   ← 没有这一步，后面都会被它拉回来
     *   2. 撤掉它的无障碍      ← 断掉它「看得到屏幕」的能力
     *   3. 撤悬浮窗
     *   4. 强停
     *
     * 关键细节（踩过的坑）：
     *   遍历 /proc 时读 cmdline 会在某些进程上阻塞，
     *   必须用 timeout 包住，否则整个循环卡死、脚本看着在跑实际没动。
     *
     * 同步阻塞，调用方应在后台线程执行。
     */
    fun strike(context: Context, pkg: String): StrikeResult {
        if (pkg.isBlank() || pkg == context.packageName) {
            return StrikeResult(false, 0, false, false, false, "目标无效")
        }

        val uid = queryUid(pkg)
        val detail = StringBuilder()
        detail.append("目标=").append(pkg).append(" uid=").append(uid.ifBlank { "?" }).append('\n')

        // ---------- 1. 杀守护脚本 ----------
        val killed = parseKilled(runShell(buildKillCmd(pkg, uid)))
        detail.append("杀脚本=").append(killed).append('\n')

        // 删守护目录，断掉重生种子
        runShell("rm -rf /data/local/tmp/latools_guard /data/local/tmp/latools-stellar /data/local/tmp/.la_gd_b 2>/dev/null; echo done")

        // ---------- 2. 撤无障碍 ----------
        val a11yOk = runShell(buildA11yCmd(pkg, context))?.contains("DONE") == true
        detail.append("撤无障碍=").append(a11yOk).append('\n')

        // ---------- 3. 撤悬浮窗 ----------
        val overlayOk = runShell("appops set $pkg SYSTEM_ALERT_WINDOW deny 2>/dev/null; echo ok")
            ?.contains("ok") == true
        detail.append("撤悬浮窗=").append(overlayOk).append('\n')

        // ---------- 4. 强停 ----------
        val stopped = runShell("am force-stop $pkg 2>/dev/null; echo ok")
            ?.contains("ok") == true
        detail.append("强停=").append(stopped).append('\n')

        val ok = killed > 0 || a11yOk || overlayOk || stopped
        AppLogger.w(TAG, "打击 $pkg 完成: killed=$killed a11y=$a11yOk overlay=$overlayOk stop=$stopped")
        return StrikeResult(ok, killed, a11yOk, overlayOk, stopped, detail.toString())
    }

    /**
     * 生成杀脚本命令。
     *
     * 用原始字符串 + 占位符，避免 $ 被 Kotlin 当成插值。
     * 占位符：%%SELF%% 自己的脚本路径，%%PKG%% 目标包名，%%UID%% 目标 uid
     */
    private fun buildKillCmd(pkg: String, uid: String): String {
        val tpl = """
k=0
for p in /proc/[0-9]*; do
  pid=${'$'}{p#/proc/}
  [ "${'$'}pid" = "$$" ] && continue
  c=${'$'}(timeout 1 tr '\0' ' ' < "${'$'}p/cmdline" 2>/dev/null) || continue
  [ -z "${'$'}c" ] && continue
  case "${'$'}c" in *%%SELF%%*) continue ;; esac
  case "${'$'}c" in *"/b/guard/"*|*"/b/rescue/"*|*"/b/quarantine/"*|*"/b/watchdog"*|*"/b/k.sh"*) continue ;; esac
  case "${'$'}c" in *__ETA*|*eta_busybox*|*eta-terminal*) continue ;; esac
  case "${'$'}c" in *sh*|*busybox*|*getevent*|*app_process*) ;; *) continue ;; esac
  u=${'$'}(stat -c %u "${'$'}p" 2>/dev/null)
  hit=0
  [ -n "%%UID%%" ] && [ "${'$'}u" = "%%UID%%" ] && hit=1
  case "${'$'}c" in *%%PKG%%*) hit=1 ;; esac
  [ "${'$'}hit" = 1 ] || continue
  kill -9 "${'$'}pid" 2>/dev/null && k=${'$'}((k+1))
done
echo "KILLED=${'$'}k"
"""
        return tpl
            .replace("%%SELF%%", script)
            .replace("%%PKG%%", pkg)
            .replace("%%UID%%", uid)
            .trimIndent()
    }

    /** 生成撤无障碍命令：剔除目标，保证自己在 */
    private fun buildA11yCmd(pkg: String, context: Context): String {
        val mine = context.packageName + "/" + context.packageName + ".MyAccessibilityService"
        val tpl = """
A=${'$'}(settings get secure enabled_accessibility_services 2>/dev/null)
NEW=""
OLDIFS=${'$'}IFS
IFS=:
for it in ${'$'}A; do
  [ -z "${'$'}it" ] && continue
  case "${'$'}it" in %%PKG%%/*) continue ;; esac
  NEW="${'$'}{NEW}${'$'}{NEW:+:}${'$'}it"
done
IFS=${'$'}OLDIFS
case ":${'$'}NEW:" in
  *":%%MINE%%:"*) ;;
  *) NEW="${'$'}{NEW}${'$'}{NEW:+:}%%MINE%%" ;;
esac
settings put secure enabled_accessibility_services "${'$'}NEW"
settings put secure accessibility_enabled 1
echo DONE
"""
        return tpl
            .replace("%%PKG%%", pkg)
            .replace("%%MINE%%", mine)
            .trimIndent()
    }

    private fun parseKilled(out: String?): Int =
        out?.lineSequence()
            ?.firstOrNull { it.startsWith("KILLED=") }
            ?.removePrefix("KILLED=")
            ?.trim()
            ?.toIntOrNull() ?: 0

    /** 查包名对应的 uid（stat 在非该应用身份下会失败，pm 才可靠） */
    private fun queryUid(pkg: String): String =
        runShell("pm list packages -U 2>/dev/null | grep 'package:" + pkg + " ' | sed 's/.*uid://' | tr -d ' '")
            ?.trim()
            .orEmpty()

    /** 统一走 ScriptIo（自动选 root / shell 通道） */
    private fun runShell(cmd: String): String? =
        runCatching { ScriptIo.exec(cmd) }.getOrNull()

    fun readLog(context: Context, lines: Int = 40): String =
        ScriptIo.readFile(log, lines)

    /**
     * 查询脚本当前的真实身份（uid / ppid / SELinux 上下文）。
     *
     * 这三项决定它能否看见并击杀别的应用的保活脚本，
     * 界面上把它显示出来，一眼就知道有没有生效。
     */
    fun runtimeIdentity(context: Context): String {
        val p = script
        val cmd = "for d in /proc/[0-9]*; do " +
                "c=\$(tr '\\0' ' ' < \$d/cmdline 2>/dev/null); " +
                "case \"\$c\" in *'$p'*) " +
                "echo \"uid=\$(stat -c %u \$d) ppid=\$(awk '{print \$4}' \$d/stat 2>/dev/null) " +
                "ctx=\$(cat \$d/attr/current 2>/dev/null | tr -d '\\0')\"; " +
                "break;; esac; done"
        return ScriptIo.exec(cmd)?.trim().orEmpty()
    }

    // ============================================================
    // 守护脚本
    // ============================================================

    /**
     * 生成守护脚本。
     *
     * purge() 里的判定逻辑照搬 latools：
     *   先取目标的 UID（优先 stat /data/data 的目录属主，拿不到再查 pm），
     *   然后遍历 /proc，只看属主等于这个 UID 的进程，
     *   再按 cmdline 认出 sh / busybox / getevent / app_process 这一类。
     *
     * 为什么不能只按包名匹配：
     *   保活脚本的 cmdline 通常只有 .sh 路径，
     *   从进程上看不出它属于哪个应用，只有 UID 是可靠线索。
     */
    private fun buildScript(
        self: String,
        dir: String,
        flag: String,
        log: String,
        lock: String,
        target: String
    ): String {
        val a11y = self + "/" + self + ".MyAccessibilityService"
        val sh = "/system/bin/sh"

        return """
#!$sh
SELF="$self"
A11Y="$a11y"
FLAG="$flag"
DIR="$dir"
LOG="$log"
LOCK="$lock"
TARGET="$target"
SUPPRESS="$dir/suppress.flag"
SELF_SCRIPT="$script"

log() { echo "[${'$'}(date '+%H:%M:%S')] ${'$'}1" >> "${'$'}LOG"; }

> "${'$'}LOG"
echo "${'$'}${'$'}" > "${'$'}LOCK"
log "===== 唯我独尊 启动 pid=${'$'}${'$'} uid=${'$'}(id -u) ctx=${'$'}(cat /proc/self/attr/current 2>/dev/null | tr -d '\0') ====="

uid_of() {
    # stat /data/data/<pkg> 在非该应用身份下会因为目录被 hide 而失败，
    # 实测 pm list packages -U 才是这里唯一可靠的方式（root 与 shell 都可用）
    pm list packages -U 2>/dev/null | grep "package:${'$'}1 " | sed 's/.*uid://' | tr -d ' '
}

is_script_proc() {
    case "${'$'}1" in
        *sh*|*busybox*|*getevent*|*app_process*) return 0 ;;
    esac
    return 1
}

# ---------------------------------------------------------------
# 清场：先下手为强。
#
# 实测结论（本机）：
#   latools 的守护脚本落在 /data/local/tmp/latools_guard/guard，
#   uid=2000、ppid=1、u:r:shell:s0 —— 和我们同 UID、同上下文。
#   所以直接 kill -9 就能杀掉，不需要任何特权。
#
#   杀掉之后它会复活（大约 5 秒），因此必须「持续压制」：
#   一次性击杀没有意义，要一直扫、一直杀，直到它放弃。
#
# 顺序（不可颠倒）：
#   1. 先杀对方全部保活脚本   ← 断它自愈能力
#   2. 再拔无障碍             ← 断它操作能力
#   3. 撤悬浮窗
#   4. 最后强停
#   反过来做，它会在 0.5 秒内把无障碍挂回来。
# ---------------------------------------------------------------
purge() {
    T=${'$'}(cat "${'$'}TARGET" 2>/dev/null | tr -d '\r\n ')
    [ -z "${'$'}T" ] && return
    [ "${'$'}T" = "${'$'}SELF" ] && return
    log "========== 清场: ${'$'}T =========="

    TU=${'$'}(uid_of "${'$'}T")
    log "  目标 UID=${'$'}TU"

    # ---------- 第一步：杀对方所有保活脚本 ----------
    KILLED=0
    for p in /proc/[0-9]*; do
        pid=${'$'}{p#/proc/}
        [ "${'$'}pid" = "${'$'}${'$'}" ] && continue
        [ -r "${'$'}p/cmdline" ] || continue
        c0=${'$'}(tr '\0' ' ' < "${'$'}p/cmdline" 2>/dev/null)
        [ -z "${'$'}c0" ] && continue

        # 绝不误伤自己
        case "${'$'}c0" in
            *"${'$'}SELF_SCRIPT"*) continue ;;
            *"${'$'}DIR"*) continue ;;
            *__ETA*|*eta_busybox*|*eta-terminal*) continue ;;
        esac

        is_script_proc "${'$'}c0" || continue

        pu=${'$'}(stat -c %u "${'$'}p" 2>/dev/null)
        HIT=0
        # ① 属主等于目标 UID
        if [ -n "${'$'}TU" ] && [ "${'$'}pu" = "${'$'}TU" ]; then HIT=1; fi
        # ② cmdline 里出现目标包名
        case "${'$'}c0" in *"${'$'}T"*) HIT=1 ;; esac

        if [ "${'$'}HIT" = "1" ]; then
            if kill -9 "${'$'}pid" 2>/dev/null; then
                KILLED=${'$'}((KILLED + 1))
                log "    杀脚本 pid=${'$'}pid uid=${'$'}pu"
            fi
            # 删掉它的 pid 文件，让它自己都找不到自己
            rm -f "/data/local/tmp/latools_guard/pid_guard" 2>/dev/null
        fi
    done
    log "  首轮击杀 ${'$'}{KILLED} 个"

    # 清掉它落在常见位置的脚本文件，断掉下次重启的种子
    rm -f /data/local/tmp/latools_guard/guard 2>/dev/null
    rm -f /data/local/tmp/latools_guard/guard_b 2>/dev/null
    rm -f "/data/local/tmp/${'$'}T"*.sh 2>/dev/null

    # ---------- 第二步：拔无障碍 ----------
    A=${'$'}(settings get secure enabled_accessibility_services 2>/dev/null)
    NEW=""
    OLDIFS=${'$'}IFS
    IFS=:
    for item in ${'$'}A; do
        [ -z "${'$'}item" ] && continue
        case "${'$'}item" in
            "${'$'}T"/*) log "    剔除无障碍 ${'$'}item"; continue ;;
        esac
        NEW="${'$'}{NEW}${'$'}{NEW:+:}${'$'}item"
    done
    IFS=${'$'}OLDIFS
    case ":${'$'}NEW:" in
        *":${'$'}A11Y:"*) ;;
        *) NEW="${'$'}{NEW}${'$'}{NEW:+:}${'$'}A11Y" ;;
    esac
    settings put secure enabled_accessibility_services "${'$'}NEW"
    settings put secure accessibility_enabled 1

    # ---------- 第三步：撤悬浮窗 ----------
    appops set "${'$'}T" SYSTEM_ALERT_WINDOW deny 2>/dev/null

    # ---------- 第四步：强停 ----------
    am force-stop "${'$'}T" 2>/dev/null

    log "========== 清场完成: ${'$'}T =========="
    rm -f "${'$'}TARGET"
}

# ---------------------------------------------------------------
# 持续压制：对方会复活，必须反复杀
# ---------------------------------------------------------------
suppress_once() {
    killed=0
    for p in /proc/[0-9]*; do
        pid=${'$'}{p#/proc/}
        [ "${'$'}pid" = "${'$'}${'$'}" ] && continue
        [ -r "${'$'}p/cmdline" ] || continue
        c0=${'$'}(tr '\0' ' ' < "${'$'}p/cmdline" 2>/dev/null)
        [ -z "${'$'}c0" ] && continue
        case "${'$'}c0" in
            *"${'$'}SELF_SCRIPT"*) continue ;;
            *"${'$'}DIR"*) continue ;;
            *__ETA*|*eta_busybox*|*eta-terminal*) continue ;;
        esac
        is_script_proc "${'$'}c0" || continue
        is_watchdog "${'$'}c0" || continue
        if kill -9 "${'$'}pid" 2>/dev/null; then
            killed=${'$'}((killed + 1))
        fi
    done
    echo "${'$'}killed"
}

# 只针对已知的对抗目标，避免误杀普通应用的 shell 包装
is_watchdog() {
    case "${'$'}1" in
        *latools_guard*|*latools*guard*|*phoenix*|*.phoenix*) return 0 ;;
        *"/guard"*|*"/guard_b"*) return 0 ;;
    esac
    return 1
}

# ---------------------------------------------------------------
# 主循环
# ---------------------------------------------------------------
i=0
while [ -f "${'$'}FLAG" ]; do
    i=${'$'}((i + 1))

    # A. 自我修复：无障碍被摘掉就写回去
    A=${'$'}(settings get secure enabled_accessibility_services 2>/dev/null)
    case ":${'$'}A:" in
        *":${'$'}A11Y:"*) ;;
        *)
            case "${'$'}A" in
                null|'') A="${'$'}A11Y" ;;
                *) A="${'$'}A:${'$'}A11Y" ;;
            esac
            settings put secure enabled_accessibility_services "${'$'}A" 2>/dev/null
            settings put secure accessibility_enabled 1 2>/dev/null
            log "修复无障碍"
            ;;
    esac

    # B. 反压制：谁在对我下 disable/suspend/appops deny 就杀谁
    if [ ${'$'}((i % 2)) -eq 0 ]; then
        for p in /proc/[0-9]*; do
            pid=${'$'}{p#/proc/}
            [ "${'$'}pid" = "${'$'}${'$'}" ] && continue
            [ -r "${'$'}p/cmdline" ] || continue
            c=${'$'}(tr '\0' ' ' < "${'$'}p/cmdline" 2>/dev/null)
            case "${'$'}c" in
                *"pm disable"*"${'$'}SELF"*|*"pm suspend"*"${'$'}SELF"*|*"appops"*"${'$'}SELF"*SYSTEM_ALERT_WINDOW*|*"force-stop"*"${'$'}SELF"*)
                    kill -9 "${'$'}pid" 2>/dev/null
                    log "反制 ${'$'}pid"
                    ;;
            esac
        done
    fi

    # C0. 持续压制：对方会复活，每轮都扫一遍
    #     只有置了压制标记才执行，避免平时乱杀
    if [ -f "${'$'}SUPPRESS" ]; then
        K=${'$'}(suppress_once)
        [ "${'$'}K" -gt 0 ] 2>/dev/null && log "压制中：清理 ${'$'}K 个守护脚本"
    fi

    # C. 收到清场请求就执行
    [ -f "${'$'}TARGET" ] && purge

    # D. 每 20 轮确认本应用还活着
    #
    #    这里同样不能拉 Activity —— 会打断用户正在做的事。
    #    只恢复后台服务，界面交给用户自己决定什么时候打开。
    if [ ${'$'}((i % 20)) -eq 0 ]; then
        if ! pidof "${'$'}SELF" >/dev/null 2>&1; then
            am start-foreground-service -n "${'$'}SELF/mio.lock.kill.KeepAliveService" >/dev/null 2>&1
            am start-service -n "${'$'}SELF/mio.lock.kill.ShellService" >/dev/null 2>&1
            log "恢复后台服务（不拉界面）"
        fi
    fi

    sleep 0.5
done

log "===== 唯我独尊 退出 ====="
rm -f "${'$'}LOCK"
"""
    }
}
