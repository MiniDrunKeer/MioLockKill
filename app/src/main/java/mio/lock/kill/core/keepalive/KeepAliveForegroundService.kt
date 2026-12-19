package mio.lock.kill.core.keepalive

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import mio.lock.kill.MainActivity
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

class KeepAliveForegroundService : Service() {

    companion object {
        private const val TAG = "KeepAliveForegroundService"

        const val ACTION_START = "mio.lock.kill.KEEPALIVE_START"
        const val ACTION_STOP = "mio.lock.kill.KEEPALIVE_STOP"

        private const val CHANNEL_ID = "mio_keepalive_channel"
        private const val NOTIF_ID = 9101
    }

    override fun onCreate() {
        super.onCreate()
        AppLogger.i(TAG, "onCreate")
        createChannel()
        startForegroundCompat()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppLogger.i(TAG, "onStartCommand action=${intent?.action}")

        when (intent?.action) {
            ACTION_STOP -> {
                AppLogger.i(TAG, "收到 STOP，停止")
                stopForeground(true)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                createChannel()
                startForegroundCompat()
            }
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * ★ 划掉最近任务卡片时触发，尝试 1 秒后重启自己
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        AppLogger.i(TAG, "★ onTaskRemoved 被调用")
        try {
            val restartIntent = Intent(applicationContext, KeepAliveForegroundService::class.java)
            restartIntent.action = ACTION_START
            val pi = PendingIntent.getService(
                this, 1, restartIntent,
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            )
            val am = getSystemService(AlarmManager::class.java)
            am?.set(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + 1000,
                pi
            )
            AppLogger.i(TAG, "✓ 已设置 1s 后重启")
        } catch (e: Exception) {
            AppLogger.e(TAG, "✗ 设置重启失败: ${e.message}")
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        super.onDestroy()
        AppLogger.i(TAG, "onDestroy")
    }

    // ============================================================
    // 通知
    // ============================================================

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "守护",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "守护运行中"
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    /**
     * 动态获取当前 App 名，兼容随机化
     */
    private fun getDynamicAppLabel(): String {
        return try {
            val ai = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (e: Exception) {
            AppLogger.w(TAG, "getApplicationLabel 失败: ${e.message}")
            "App"
        }
    }

    private fun buildNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val appLabel = getDynamicAppLabel()
        val title = "$appLabel · 运行中"
        val text = "点击进入管理"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pending)
            .setOngoing(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun startForegroundCompat() {
        try {
            val notif = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID,
                    notif,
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