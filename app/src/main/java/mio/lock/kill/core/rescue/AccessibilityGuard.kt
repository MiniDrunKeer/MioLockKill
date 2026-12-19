package mio.lock.kill.core.rescue

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 无障碍守护器。
 *
 * 救援窗显示期间，每 0.3 秒校验一次无障碍列表：
 *  - 只有自己 → 什么都不做
 *  - 被别人抢回 → 立即重新写入，把对方再次踢出
 *
 * 退出时恢复原始列表，保证不影响用户其他无障碍应用。
 */
object AccessibilityGuard {

    private const val TAG = "A11yGuard"

    /** 校验间隔 */
    private const val INTERVAL_MS = 300L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    /** 启动前的原始列表，退出时还原 */
    private var originalList: String? = null

    val isRunning: Boolean get() = job?.isActive == true

    /**
     * 开始抢占并守护。
     *
     * @return 首次写入是否成功
     */
    fun start(context: Context): Boolean {
        stop()

        // 记录原始列表，便于还原
        originalList = AccessibilityClaim.readCurrent()
        AppLogger.i(TAG, "原始无障碍: " + originalList)

        val ok = AccessibilityClaim.claimExclusive(context)
        AppLogger.i(TAG, "首次抢占: " + ok)

        job = scope.launch {
            while (isActive) {
                delay(INTERVAL_MS)
                try {
                    if (!AccessibilityClaim.verify(context)) {
                        AppLogger.w(TAG, "无障碍被抢回，重新写入")
                        AccessibilityClaim.claimExclusive(context)
                    }
                } catch (e: Throwable) {
                    AppLogger.e(TAG, "守护异常: " + e.message)
                }
            }
        }
        return ok
    }

    /** 停止守护并还原原始列表 */
    fun stop() {
        job?.cancel()
        job = null

        val origin = originalList
        if (origin != null && origin.isNotBlank() && origin != "null") {
            AccessibilityClaim.restore(origin)
            AppLogger.i(TAG, "已还原无障碍: " + origin)
        }
        originalList = null
    }
}
