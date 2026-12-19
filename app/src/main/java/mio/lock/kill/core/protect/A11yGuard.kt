package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 无障碍守卫。
 *
 * 作用只有一个：**保证自己的无障碍服务始终在系统列表里**。
 *
 * 为什么需要单独一个类：
 *   面板显示期间是最脆弱的时刻 —— 我们正在抢屏，
 *   对方（锁机类应用）如果能在这时候把我们无障碍摘掉，
 *   我们就瞎了：看不到窗口、弹不了面板、也压制不了它。
 *
 *   所以每次发现「自己不在列表里」，就来一次完整反制：
 *     1. 杀掉正在顶替的包的守护脚本
 *     2. 把它的无障碍从列表里剔除
 *     3. 把自己写回去
 */
object A11yGuard {

    private const val TAG = "A11yGuard"

    private fun selfService(context: Context): String =
        context.packageName + "/" + context.packageName + ".MyAccessibilityService"

    private fun exec(cmd: String): String? =
        runCatching { ShizukuCommandRunner.execute(cmd) }
            .getOrNull()
            ?: runCatching { ShizukuCommandRunner.executeAsRoot(cmd) }.getOrNull()

    /** 读当前无障碍列表 */
    fun currentList(): List<String> {
        val raw = exec("settings get secure enabled_accessibility_services") ?: return emptyList()
        val t = raw.trim()
        if (t.isEmpty() || t == "null") return emptyList()
        return t.split(':').map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** 自己是否在列表里 */
    fun selfEnabled(context: Context): Boolean =
        currentList().any { it == selfService(context) }

    /**
     * 反制：把自己写回列表，同时把顶替者拔掉。
     *
     * 顶替者怎么找：
     *   列表里除自己和 Eta 之外、且当前正在跑的第三方无障碍。
     *   这一步不做过度猜测 —— 只处理「确实在无障碍列表里」的包，
     *   避免误伤只是开了悬浮窗但没开无障碍的普通应用。
     */
    fun fightBack(context: Context) {
        val self = selfService(context)
        val me = context.packageName
        val list = currentList()

        // 找出需要剔除的：不是自己、不是 Eta
        val suspects = list
            .filter { it != self }
            .mapNotNull { item -> item.substringBefore('/').takeIf { it.isNotBlank() } }
            .filter { it != me && it != "io.github.mangi.eta" }
            .distinct()

        if (suspects.isNotEmpty()) {
            AppLogger.w(TAG, "顶替者候选: " + suspects.joinToString())
            for (pkg in suspects) {
                // 杀它的守护脚本 + 撤悬浮窗 + 强停
                runCatching {
                    SovereignSuppressor.strike(context, pkg)
                    AppLogger.w(TAG, "已反制 $pkg")
                }
            }
        }

        // 把自己写回列表（同时剔掉嫌疑者）
        val keep = list.filter { item ->
            val p = item.substringBefore('/')
            p == me || p == "io.github.mangi.eta" || p !in suspects
        }
        val merged = (if (keep.any { it == self }) keep else listOf(self) + keep).joinToString(":")

        exec("settings put secure enabled_accessibility_services '$merged'")
        exec("settings put secure accessibility_enabled 1")

        AppLogger.w(TAG, "无障碍已恢复: $merged")
    }

    /** 只把自己写回去，不动别人（轻量版，用于常规自愈） */
    fun ensureSelf(context: Context) {
        if (selfEnabled(context)) return
        val self = selfService(context)
        val list = currentList()
        val merged = (list + self).distinct().joinToString(":")
        exec("settings put secure enabled_accessibility_services '$merged'")
        exec("settings put secure accessibility_enabled 1")
        AppLogger.w(TAG, "无障碍自愈: $merged")
    }
}
