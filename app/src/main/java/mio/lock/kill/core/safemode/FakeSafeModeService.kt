package mio.lock.kill.core.safemode

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import mio.lock.kill.MainActivity
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

class FakeSafeModeService : Service() {

    companion object {
        private const val TAG = "FakeSafeModeService"
        const val ACTION_START = "mio.lock.kill.FAKE_SAFE_START"
        const val ACTION_STOP = "mio.lock.kill.FAKE_SAFE_STOP"
        private const val CHANNEL_ID = "fake_safe_channel"
        private const val NOTIF_ID = 9201

        fun start(context: Context) {
            val i = Intent(context, FakeSafeModeService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        fun stop(context: Context) {
            val i = Intent(context, FakeSafeModeService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(i)
            } catch (_: Exception) {}
        }
    }

    private var overlay: FakeSafeModeOverlay? = null

    override fun onCreate() {
        super.onCreate()
        AppLogger.i(TAG, "onCreate")
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppLogger.i(TAG, "onStartCommand action=${intent?.action}")

        when (intent?.action) {
            ACTION_STOP -> {
                AppLogger.i(TAG, "收到 STOP")
                overlay?.hide()
                overlay = null
                stopForeground(true)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                startForegroundCompat()
                showOverlay()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        overlay?.hide()
        overlay = null
        AppLogger.i(TAG, "onDestroy")
    }

    private fun showOverlay() {
        if (overlay == null) {
            overlay = FakeSafeModeOverlay(this) {
                AppLogger.i(TAG, "用户点击悬浮窗，关闭伪安全模式")
                FakeSafeModeManager.disable(applicationContext)
            }
        }
        overlay?.show()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "安全模式",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
            )
        }
    }

    private fun startForegroundCompat() {
        val intent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("安全模式已启用")
            .setContentText("点击进入管理")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID, notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIF_ID, notif)
            }
            AppLogger.i(TAG, "startForeground 成功")
        } catch (e: Exception) {
            AppLogger.e(TAG, "startForeground 失败: ${e.message}")
        }
    }
}