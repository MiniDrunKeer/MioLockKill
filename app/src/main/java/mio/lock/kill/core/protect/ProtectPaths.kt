package mio.lock.kill.core.protect

import android.content.Context
import java.util.UUID

/**
 * 脚本统一根目录。
 *
 * 每次开启防护都换一个随机路径：
 * 对手（如 latools）按固定路径删脚本、按 cmdline 特征杀进程，
 * 路径随机化后这些清理全部扑空。
 *
 * 路径持久化在 SharedPreferences，重启后复用，
 * 避免旧进程找不到新位置。
 */
object ProtectPaths {

    private const val PREFS = "protect_paths"
    private const val KEY_ROOT = "root"

    /** 旧版本固定路径，用于清理 */
    private const val LEGACY = "/data/local/tmp/mio_lock_kill"

    @Volatile
    private var cached: String = LEGACY

    /** 所有脚本的统一根目录（随机） */
    val root: String
        get() = cached

    /**
     * 初始化随机路径。
     *
     * @param context 上下文
     * @param rotate true = 强制换新路径（每次开防护都换）；false = 复用上次的
     * @return 当前根目录
     */
    fun ensure(context: Context, rotate: Boolean): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_ROOT, null)

        val path = if (!rotate && !saved.isNullOrBlank()) {
            saved
        } else {
            // 目录名纯随机，不含任何可识别关键字
            val seg = UUID.randomUUID().toString().replace("-", "").take(12)
            val dir = "$BASE/." + seg + "/b"
            prefs.edit().putString(KEY_ROOT, dir).apply()
            dir
        }
        cached = path

        // 换新路径时，把历史残留的随机目录清掉，否则 /data/local/tmp 会无限膨胀
        if (path != saved) {
            Thread {
                runCatching { pruneStale() }
            }.start()
        }

        return path
    }

    /**
     * 清理历史遗留的随机目录。
     *
     * 每次开防护都会生成一个新的 `.<12位十六进制>/b`，旧目录没人回收，
     * 实测跑一段时间后 /data/local/tmp 能涨到 1.8G。
     *
     * 只删符合**本应用命名特征**且**当前不在使用**的目录：
     *   - 名字形如 `.<12位hex>`
     *   - 内部含 `b/` 子目录（本应用的结构）
     *   - 不是 ProtectPaths.root
     *   - 目录里没有活跃的脚本进程在引用
     *
     * 不做全盘 rm，避免误删别的应用（比如 eta、epic_ebpf_dump）。
     */
    fun pruneStale() {
        val keep = cached
        val cmd = buildString {
            append("for d in /data/local/tmp/.*; do ")
            append("[ -d \"\$d\" ] || continue; ")
            append("n=\${d##*/}; ")
            // 只认 .<12位hex> 形式
            append("case \"\$n\" in ")
            append(".[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]) ;; ")
            append("*) continue ;; esac; ")
            // 必须是本应用结构（含 b 子目录）
            append("[ -d \"\$d/b\" ] || continue; ")
            // 跳过当前在用的
            append("[ \"\$d\" = \"").append(keep).append("\" ] && continue; ")
            append("case \"\$d\" in \"").append(keep).append("\"*) continue ;; esac; ")
            // 目录里还有活跃脚本就跳过
            append("if ls \"\$d/b\"/*/sh/*.sh >/dev/null 2>&1; then ")
            append("  busy=0; ")
            append("  for f in \"\$d\"/b/*/sh/*.sh; do ")
            append("    [ -f \"\$f\" ] || continue; ")
            append("    if pgrep -f \"\$f\" >/dev/null 2>&1; then busy=1; break; fi; ")
            append("  done; ")
            append("  [ \"\$busy\" = 1 ] && continue; ")
            append("fi; ")
            append("rm -rf \"\$d\" 2>/dev/null && echo \"PRUNED \$d\"; ")
            append("done")
        }
        runCatching { ScriptIo.exec(cmd) }
    }

    private const val BASE = "/data/local/tmp"

    /** 老版本固定目录 */
    fun legacyRoots(): List<String> = listOf(LEGACY)

    /**
     * 老版本会生成这些脚本，运行前必须清掉。
     */
    val legacyScripts: List<String>
        get() = legacyRoots().flatMap {
            listOf(
                "$it/rescue_daemon.sh",
                "$it/rescue/rescue_daemon.sh",
                "$it/watchdog.sh",
                "$it/guard/sh/guard.sh",
                "$it/rescue/sh/rescue.sh",
                "$it/quarantine/sh/quarantine.sh"
            )
        }

    /** 老版本进程的关键字（pkill -f 用） */
    val legacyProcessPatterns: List<String>
        get() = listOf("rescue_daemon.sh", LEGACY + "/")
}
