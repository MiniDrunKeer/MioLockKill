package mio.lock.kill.core.keepalive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 接收 sh 脚本广播，拉起 KeepAliveForegroundService。
 *
 * sh 里：am broadcast -a mio.lock.kill.RESTART_KEEPALIVE
 */
class KeepAliveDaemonReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "KeepAliveDaemonReceiver"
        const val ACTION_RESTART = "mio.lock.kill.RESTART_KEEPALIVE"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_RESTART) return

        AppLogger.i(TAG, "收到重启广播，尝试启动 KeepAliveForegroundService")

        try {
            val serviceIntent = Intent(context, KeepAliveForegroundService::class.java)
            serviceIntent.action = KeepAliveForegroundService.ACTION_START

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
            AppLogger.i(TAG, "startForegroundService 调用成功")
        } catch (e: Exception) {
            AppLogger.e(TAG, "启动 Service 失败: ${e.message}")
        }
    }
}