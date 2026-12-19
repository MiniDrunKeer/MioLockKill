package mio.lock.kill.core.guard

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * 守护事件通知。
 */
object GuardNotifier {

    private const val CHANNEL_ID = "guard_events"
    private const val CHANNEL_NAME = "防护事件"

    private fun ensureChannel(context: Context): NotificationManager? {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "拦截与自愈事件提醒"
                        enableVibration(true)
                    }
                )
            }
        }
        return nm
    }

    /**
     * 通知一次处置事件。
     */
    fun notifyEvent(context: Context, event: GuardEvent) {
        val nm = ensureChannel(context) ?: return

        val title = when (event.action) {
            "uninstalled" -> "已卸载恶意应用"
            "stopped" -> "已拦截恶意应用"
            else -> "防护事件"
        }

        val text = buildString {
            append(event.target)
            if (event.state.isNotBlank()) {
                append("（")
                append(stateLabel(event.state))
                append("）")
            }
        }

        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pi = launch?.let {
            PendingIntent.getActivity(
                context,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(mio.lock.kill.R.drawable.icon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .apply { if (pi != null) setContentIntent(pi) }
            .build()

        runCatching {
            nm.notify(event.target.hashCode() and 0xFFFF, notification)
        }
    }

    private fun stateLabel(state: String): String = when (state) {
        GuardConfig.STATE_GONE -> "应用被卸载"
        GuardConfig.STATE_DISABLED -> "应用被禁用"
        GuardConfig.STATE_SUSPENDED -> "应用被挂起"
        GuardConfig.STATE_A11Y_OFF -> "无障碍被关闭"
        GuardConfig.STATE_A11Y_LOST -> "无障碍服务被移除"
        "GUARD_KILLED" -> "守护被反复打断"
        else -> state
    }
}
