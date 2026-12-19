package mio.lock.kill.core.protect

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 浮层被覆盖时的即时回收器。
 *
 * 为什么不用轮询：
 *   轮询有天然延迟（最短也有一拍），而对抗方挂出全屏浮层是
 *   瞬间完成的 —— 等下一拍再处理，用户已经看到自己被盖住了。
 *
 * 事件驱动：
 *   AccessibilityService 的 TYPE_WINDOWS_CHANGED 会在窗口层级
 *   任何变化时立即回调（有新窗口添加、移除都会触发）。
 *   我们在这个回调里做一次判断，命中就当场压制。
 *
 * 防抖：
 *   一次层级变化往往伴随多个事件（add + relayout + state change），
 *   所以 60ms 内的重复事件合并成一次，避免同一秒打几十次 shell。
 *
 * 兜底：
 *   事件不是 100% 可靠（部分 ROM 会漏），因此保留一个 500ms 的
 *   低频心跳做兜底；正常情况它什么都不做，只做一次本地判断。
 */
object OverlayGuard {

    private const val TAG = "OverlayGuard"

    /** 事件防抖窗口 */
    private const val DEBOUNCE_MS = 60L

    /** 低频兜底心跳 */
    private const val HEARTBEAT_MS = 500L

    private val main = Handler(Looper.getMainLooper())

    private var service: AccessibilityService? = null
    private var lastCheck = 0L
    private var heartbeat: Runnable? = null

    /** 记录已处置过的包，避免同一包反复压制 */
    private val handled = HashSet<String>()

    fun attach(s: AccessibilityService) {
        service = s
        handled.clear()
        startHeartbeat()
        AppLogger.i(TAG, "守卫已启动（事件驱动 + 心跳兜底）")
    }

    fun detach() {
        service = null
        stopHeartbeat()
        handled.clear()
    }

    /**
     * 窗口层级发生变动时由无障碍服务调用。
     * 这是「立马压制」的入口 —— 事件到达即判断，不等待任何定时器。
     */
    fun onWindowsChanged() {
        val now = System.currentTimeMillis()
        if (now - lastCheck < DEBOUNCE_MS) return
        lastCheck = now
        main.post { checkAndSuppress() }
    }

    private fun checkAndSuppress() {
        val s = service ?: return
        val dm = s.resources.displayMetrics
        val sw = dm.widthPixels
        val sh = dm.heightPixels

        // 本地字段判断，不跨进程
        // 悬浮球几何：用它精确定位「自己那块窗口」在 Z 序里的位置
        val geo = RescueFloatBall.geometry()
        if (geo[2] <= 0) return

        val r = OverlayTopology.quickCheck(s, geo[0], geo[1], geo[2], geo[2])
        if (!r.covered) return

        // 认人（这一步才有 IPC 开销），认不出来不动手
        val pkg = OverlayTopology.findCoverer(s, geo[0], geo[1], geo[2], geo[2]) ?: return

        // 自己绝不处置自己
        if (pkg == s.packageName || pkg.startsWith(s.packageName + ".")) return

        // 系统界面不杀
        if (OverlayTopology.isDesktopOrSystem(s, pkg)) return

        if (!handled.add(pkg)) {
            // 已经处理过这个包，说明它又挂回来了 —— 再压一次
            ProtectLog.log(s, "GUARD", pkg + " 再次覆盖，重复压制")
        } else {
            ProtectLog.log(s, "GUARD", pkg + " 覆盖浮层，立即压制")
        }

        // 压制：撤悬浮窗 + 关无障碍 + 杀保活
        Thread {
            runCatching { OverlaySuppressor.suppress(s, pkg) }
                .onFailure { AppLogger.e(TAG, "压制失败: " + it.message) }
        }.apply { name = "guard-suppress"; isDaemon = true }.start()
    }

    private fun startHeartbeat() {
        stopHeartbeat()
        val r = object : Runnable {
            override fun run() {
                // 心跳只做一次本地判断，被覆盖才继续走认人流程
                checkAndSuppress()
                main.postDelayed(this, HEARTBEAT_MS)
            }
        }
        heartbeat = r
        main.postDelayed(r, HEARTBEAT_MS)
    }

    private fun stopHeartbeat() {
        heartbeat?.let { main.removeCallbacks(it) }
        heartbeat = null
    }
}
