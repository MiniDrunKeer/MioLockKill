package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 覆盖窗口扫描 —— 复刻 latools 的反覆盖检测。
 *
 * ## 为什么不用 AccessibilityService.getWindows()
 *
 * 无障碍的 getWindows() 只在「自己的服务持有焦点或事件」时才刷新，
 * 而且看不到一些系统级窗口。latools 的做法更彻底：
 *
 *   1. 直接 `dumpsys window windows`（超时 5 秒）
 *   2. 用正则逐个窗口解析 package / ty / frame / isVisible
 *   3. 只认 APPLICATION_OVERLAY、SYSTEM_ALERT、SYSTEM_OVERLAY 三种类型
 *   4. 必须 isVisible=true，且 frame 铺满屏幕
 *
 * 这样能列出**当前真正盖在最上层、且铺满全屏的悬浮窗宿主**，
 * 不管它是谁、用什么方式挂上去的。
 *
 * ## 性能
 *
 * dumpsys 本身约 100~300ms。为避免频繁调用，调用方应做节流
 * （见 [minIntervalMs]）。面板存活期间每 150ms 扫一次足够。
 */
object OverlayScanner {

    private const val TAG = "OverlayScanner"

    /** 两次扫描的最小间隔，防止把 CPU 打满 */
    private const val minIntervalMs = 120L

    @Volatile
    private var lastScanAt = 0L

    /** 一个覆盖窗口 */
    data class CoverWindow(
        val packageName: String,
        val type: String,
        val visible: Boolean,
        val fullscreen: Boolean
    ) {
        val isOverlay: Boolean
            get() = type.contains("APPLICATION_OVERLAY") ||
                type.contains("SYSTEM_ALERT") ||
                type.contains("SYSTEM_OVERLAY")

        /** 判定为「正在盖住屏幕」：是覆盖类型 + 可见 + 铺满 */
        val covering: Boolean get() = isOverlay && visible && fullscreen
    }

    private fun exec(cmd: String): String? =
        runCatching { ShizukuCommandRunner.execute(cmd) }
            .getOrNull()
            ?: runCatching { ShizukuCommandRunner.executeAsRoot(cmd) }.getOrNull()

    /**
     * 扫描当前所有窗口。
     *
     * @param force true 时忽略节流
     */
    fun scan(context: Context, force: Boolean = false): List<CoverWindow> {
        val now = System.currentTimeMillis()
        if (!force && now - lastScanAt < minIntervalMs) return emptyList()
        lastScanAt = now

        val raw = exec("dumpsys window windows") ?: return emptyList()
        if (raw.isBlank()) return emptyList()

        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels

        // 分块：每个 "Window #" 开头是一段
        val blocks = raw.split(Regex("""(?m)^\s{2}Window #"""))
        val out = ArrayList<CoverWindow>(blocks.size)

        val rePkg = Regex("""\bpackage=(\S+)""")
        val reTy = Regex("""\bty=([A-Za-z0-9_]+)""")
        val reVis = Regex("""isVisible=(true|false)""")
        val reFrame = Regex("""frame=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]""")

        for (b in blocks) {
            val pkg = rePkg.find(b)?.groupValues?.get(1)?.trim().orEmpty()
            if (pkg.isEmpty()) continue
            val ty = reTy.find(b)?.groupValues?.get(1).orEmpty()
            val vis = reVis.find(b)?.groupValues?.get(1) == "true"

            // 铺满判定：frame 的宽高 >= 屏幕的 95%
            var full = false
            reFrame.find(b)?.let { m ->
                val l = m.groupValues[1].toIntOrNull() ?: 0
                val t = m.groupValues[2].toIntOrNull() ?: 0
                val r = m.groupValues[3].toIntOrNull() ?: 0
                val bl = m.groupValues[4].toIntOrNull() ?: 0
                val w = r - l
                val h = bl - t
                full = w >= screenW * 0.95 && h >= screenH * 0.95
            }

            out += CoverWindow(pkg, ty, vis, full)
        }
        return out
    }

    /**
     * 找出正在铺满屏幕的覆盖窗口宿主，按优先级返回。
     *
     * @param exclude 排除的包名（通常是自己的包，避免把自己当成威胁）
     */
    fun coveringPackages(context: Context, exclude: String? = null, force: Boolean = false): List<String> =
        scan(context, force)
            .filter { it.covering }
            .map { it.packageName }
            .filter { it.isNotBlank() && it != exclude }
            .distinct()
            .also {
                if (it.isNotEmpty()) AppLogger.w(TAG, "全屏覆盖宿主: " + it.joinToString())
            }
}
