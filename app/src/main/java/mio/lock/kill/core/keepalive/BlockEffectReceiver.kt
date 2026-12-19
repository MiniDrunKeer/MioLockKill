package mio.lock.kill.core.keepalive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.service.accessibility.feedback.BlockEffectController
import mio.lock.kill.service.accessibility.feedback.VibrationFeedback
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 接收 sh 的拦截广播，执行：
 * 1. 振动
 * 2. 显示特效
 */
class BlockEffectReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BlockEffectReceiver"
        const val ACTION = "mio.lock.kill.BLOCK_EFFECT"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION) return

        val type = intent.getStringExtra("type") ?: "delete"
        val count = intent.getIntExtra("count", 0)
        val pkg = intent.getStringExtra("pkg") ?: ""

        AppLogger.i(TAG, "收到拦截广播: type=$type count=$count pkg=$pkg")

        // 1. 振动
        try {
            val showVibrate = MyAccessibilityService.getInstance()?.isKeyVibrateFeedback() ?: false
            if (showVibrate) {
                val vibration = VibrationFeedback(context) {
                    MyAccessibilityService.getInstance()?.isKeyVibrateFeedback() ?: false
                }
                vibration.vibrate(true)
                AppLogger.i(TAG, "振动已触发")
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "振动失败: ${e.message}")
        }

        // 2. 显示特效
        try {
            val showEffect = MyAccessibilityService.getInstance()?.isShowBlockEffect() ?: true
            if (showEffect) {
                val controller = BlockEffectController(context)
                controller.show(type)
                AppLogger.i(TAG, "特效已显示: $type")
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "特效失败: ${e.message}")
        }
    }
}