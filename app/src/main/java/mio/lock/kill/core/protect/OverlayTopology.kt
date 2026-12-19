package mio.lock.kill.core.protect

import android.view.accessibility.AccessibilityWindowInfo
import android.content.Context
import android.graphics.Rect
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 前台/窗口层级拓扑。
 *
 * 用来回答三个问题：
 *  1. 现在最上面的是谁
 *  2. 我们的浮层在不在最上层
 *  3. 有没有人盖在我们上面
 */
object OverlayTopology {

    private const val TAG = "OverlayTopology"

    /** 一次窗口快照 */
    data class Snapshot(
        /** 最上层应用的包名 */
        val topPackage: String?,
        /** 我们自己的浮层是否在最上层 */
        val selfOnTop: Boolean,
        /** 是否检测到我们的浮层（哪怕不在最上层） */
        val selfPresent: Boolean,
        /** 盖在我们上面的包名 */
        val coveringPackage: String?,
        /** 最上层是否是桌面/系统界面 */
        val topIsSystem: Boolean
    )

    /**
     * 采集当前窗口状态。
     *
     * getWindows() 按层级从高到低返回，索引 0 是最上层。
     */
    fun snapshot(context: Context): Snapshot {
        val selfPkg = context.packageName
        val svc = mio.lock.kill.MyAccessibilityService.getInstance()
            ?: return Snapshot(null, false, false, null, true)

        val windows = runCatching { svc.windows }.getOrNull()
            ?: return Snapshot(null, false, false, null, true)

        if (windows.isEmpty()) {
            return Snapshot(null, false, false, null, true)
        }

        val dm = context.resources.displayMetrics
        val sw = dm.widthPixels
        val sh = dm.heightPixels

        // 收集所有有包名的可见窗口，保持层级顺序
        val list = ArrayList<Pair<String, AccessibilityWindowInfo>>(windows.size)
        var selfIndex = -1

        for ((idx, w) in windows.withIndex()) {
            val type = w.type
            if (type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY &&
                type != AccessibilityWindowInfo.TYPE_APPLICATION
            ) continue

            val pkg = packageOf(w) ?: continue
            list.add(pkg to w)
            if (pkg == selfPkg && selfIndex < 0) selfIndex = idx
        }

        val topPkg = list.firstOrNull()?.first
        val topIsSystem = topPkg == null || isDesktopOrSystem(context, topPkg)

        if (selfIndex < 0) {
            // 我们的浮层不在列表里
            return Snapshot(
                topPackage = topPkg,
                selfOnTop = false,
                selfPresent = false,
                coveringPackage = topPkg?.takeIf { it != selfPkg && !isDesktopOrSystem(context, it) },
                topIsSystem = topIsSystem
            )
        }

        val selfOnTop = list.firstOrNull()?.first == selfPkg

        // 找出排在我们前面的覆盖者
        var covering: String? = null
        for ((pkg, w) in list) {
            if (pkg == selfPkg) break
            if (isDesktopOrSystem(context, pkg)) continue
            if (isCovering(w, sw, sh)) {
                covering = pkg
                break
            }
        }

        return Snapshot(
            topPackage = topPkg,
            selfOnTop = selfOnTop,
            selfPresent = true,
            coveringPackage = covering,
            topIsSystem = topIsSystem
        )
    }

    /** 兼容旧调用：只取覆盖者 */
    fun findCoveringApp(context: Context, selfPkg: String): String? =
        snapshot(context).coveringPackage

    private fun isCovering(w: AccessibilityWindowInfo, sw: Int, sh: Int): Boolean = runCatching {
        val r = Rect()
        w.getBoundsInScreen(r)
        r.width() >= sw * 0.9 && r.height() >= sh * 0.85
    }.getOrDefault(false)

    private fun packageOf(w: AccessibilityWindowInfo): String? = runCatching {
        w.getRoot()?.packageName?.toString()
    }.getOrNull()

    /** 桌面 / 系统界面 */
    fun isDesktopOrSystem(context: Context, pkg: String): Boolean {
        if (pkg == "com.android.systemui") return true
        if (pkg.contains("launcher", ignoreCase = true)) return true
        if (pkg.contains("systemui", ignoreCase = true)) return true

        val home = runCatching {
            val i = android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_HOME)
            context.packageManager.resolveActivity(i, 0)?.activityInfo?.packageName
        }.getOrNull()
        return pkg == home
    }

    // ============================================================
    // 轻量覆盖检测（守护高频调用，不跨进程 IPC）
    // ============================================================

    data class Covered(
        val selfPresent: Boolean,
        val covered: Boolean,
        val overlayAbove: Int
    )

    /**
     * 检测我们的 2032 浮层上方是否压着别的 2032 浮层。
     *
     * 层级前提（重要，之前搞反过）：
     *   ACCESSIBILITY_OVERLAY(2032) > APPLICATION_OVERLAY(2038)
     * 所以 2038 盖不住我们；能盖住我们的只有【后挂的 2032】。
     *
     * 同类窗口按添加顺序，后加的在上 —— 这是对抗方
     * 唯一能压住我们的方式：它用自己的无障碍服务再挂一块 2032。
     *
     * 判断只用本地字段（type / bounds），不调 getRoot()。
     */

    /**
     * 按 Z 序判断我们的浮层是否被压住。
     *
     * 关键前提（实测确认）：
     *   AccessibilityService.windows 按层级从高到低返回，下标 0 最上层。
     *   同类窗口（2032）后挂的在上 —— 对抗方唯一能压住我们的方式
     *   就是用自己的无障碍服务再挂一块 2032。
     *
     * 之前的错误做法：数「全屏 2032」的数量。
     *   可我的悬浮球只有 151x151，不是全屏，
     *   对方挂全屏时全屏计数只有 1，判定成"没被盖"，白白放过。
     *
     * 现在的做法：先定位自己那块窗口的下标，再看它前面有没有别的 2032。
     *   认自己用「尺寸 + 位置」精确匹配（自建窗口的位置只有我们知道），
     *   不依赖 getRoot()，也不依赖尺寸是否为全屏。
     *
     * @param selfLeft/selfTop/selfW/selfH 自己悬浮球的屏幕坐标与大小
     */
    fun quickCheck(
        context: Context,
        selfLeft: Int = -1,
        selfTop: Int = -1,
        selfW: Int = -1,
        selfH: Int = -1
    ): Covered {
        val svc = mio.lock.kill.MyAccessibilityService.getInstance()
            ?: return Covered(false, false, 0)
        val windows = runCatching { svc.windows }.getOrNull()
            ?: return Covered(false, false, 0)
        if (windows.isEmpty()) return Covered(false, false, 0)

        // 定位自己：取第一个与我们的窗口位置尺寸吻合的 2032
        var selfIndex = -1
        for ((i, w) in windows.withIndex()) {
            if (w.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            val r = Rect()
            runCatching { w.getBoundsInScreen(r) }
            if (selfW > 0 && selfH > 0) {
                val wOk = kotlin.math.abs(r.width() - selfW) <= 2
                val hOk = kotlin.math.abs(r.height() - selfH) <= 2
                val xOk = kotlin.math.abs(r.left - selfLeft) <= 4
                val yOk = kotlin.math.abs(r.top - selfTop) <= 4
                if (wOk && hOk && xOk && yOk) {
                    selfIndex = i
                    break
                }
            }
        }

        // 找不到自己（坐标还没同步）→ 不轻举妄动
        if (selfIndex < 0) return Covered(false, false, 0)

        // 看自己之上还有多少块 2032
        var above = 0
        for (i in 0 until selfIndex) {
            if (windows[i].type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) above++
        }

        return Covered(true, above > 0, above)
    }

    /**
     * 找出压在我们上面的那个包。
     *
     * 只认「排在我们前面」的 2032，不再用尺寸筛，
     * 也不要求对方是全屏 —— 只要有窗口压在上面就算。
     */
    fun findCoverer(
        context: Context,
        selfLeft: Int = -1,
        selfTop: Int = -1,
        selfW: Int = -1,
        selfH: Int = -1
    ): String? {
        val svc = mio.lock.kill.MyAccessibilityService.getInstance() ?: return null
        val windows = runCatching { svc.windows }.getOrNull() ?: return null

        var selfIndex = -1
        for ((i, w) in windows.withIndex()) {
            if (w.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            val r = Rect()
            runCatching { w.getBoundsInScreen(r) }
            if (selfW > 0 && selfH > 0) {
                val wOk = kotlin.math.abs(r.width() - selfW) <= 2
                val hOk = kotlin.math.abs(r.height() - selfH) <= 2
                val xOk = kotlin.math.abs(r.left - selfLeft) <= 4
                val yOk = kotlin.math.abs(r.top - selfTop) <= 4
                if (wOk && hOk && xOk && yOk) {
                    selfIndex = i
                    break
                }
            }
        }
        if (selfIndex <= 0) return null

        val selfPkg = context.packageName
        for (i in 0 until selfIndex) {
            val w = windows[i]
            if (w.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            val pkg = packageOf(w) ?: continue
            if (pkg == selfPkg || pkg.startsWith(selfPkg + ".")) continue
            return pkg
        }
        return null
    }
}
