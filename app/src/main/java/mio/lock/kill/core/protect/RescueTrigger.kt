package mio.lock.kill.core.protect

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 手动救援的统一入口。
 *
 * 音量键连按走的是 shell 脚本（getevent 监听），脚本最后会发
 * `mio.lock.kill.RESCUE_TRIGGER` 广播，由 RescueTriggerReceiver 接住并弹面板。
 *
 * 悬浮球点击没有键盘事件可听，所以这里直接构造同一条广播，
 * 让两条触发路径最终汇合到同一个接收器 —— 行为完全一致，
 * 不重复实现一套处置逻辑。
 *
 * 冷却只存在于脚本侧的按键状态机里，
 * 所以走广播这条路天然不受冷却限制（用户要求悬浮球无冷却）。
 */
object RescueTrigger {

    private const val TAG = "RescueTrigger"

    /**
     * 触发一次手动救援。
     *
     * @param fromBall true 表示来自悬浮球（无冷却）
     */
    fun fireManual(s: AccessibilityService, fromBall: Boolean = false) {
        val fg = runCatching {
            MyAccessibilityService.getInstance()?.currentForegroundPackageV2
        }.getOrNull()

        AppLogger.i(TAG, "手动触发 fromBall=" + fromBall + " fg=" + fg)

        // ★ 这里【不再】提前 hideForPanel()。
        //   之前先藏球再发广播，一旦面板因为任何原因没弹出来，
        //   球就永久消失了 —— 用户会觉得「点了球，球没了」。
        //   现在改由 ProtectOverlay.show/showDanger 在真正挂上窗口时
        //   才藏球，并在这里加一层超时兜底。
        val ctx = s.applicationContext
        dispatch(ctx, fg)

        val main = android.os.Handler(android.os.Looper.getMainLooper())
        main.postDelayed({
            if (!ProtectOverlay.isShowing()) {
                AppLogger.w(TAG, "面板未出现，补发一次")
                dispatch(ctx, fg)
            }
        }, 600)

        // 1.5 秒后还没面板：认定本次触发失败，把球恢复回来
        main.postDelayed({
            if (!ProtectOverlay.isShowing()) {
                AppLogger.w(TAG, "触发失败，恢复悬浮球")
                RescueFloatBall.restoreAfterPanel()
            }
        }, 1500)
    }

    private fun dispatch(ctx: android.content.Context, fg: String?) {
        ctx.sendBroadcast(Intent(RESCUE_ACTION).apply {
            setPackage(ctx.packageName)
            putExtra("pkg", fg ?: "")
        })
    }

    private const val RESCUE_ACTION = "mio.lock.kill.RESCUE_TRIGGER"
}
