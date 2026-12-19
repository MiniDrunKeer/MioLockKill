package mio.lock.kill.core.protect

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import kotlin.math.abs

/** 防护相关通知 */
object ProtectNotifier {

    private const val TAG = "ProtectNotifier"
    private const val CHANNEL = "mio_protect_alert"
    private const val ID_BASE = 7700

    private fun manager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val m = manager(context)
            if (m.getNotificationChannel(CHANNEL) != null) return
            m.createNotificationChannel(
                NotificationChannel(CHANNEL, "防护拦截", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "检测到可疑应用时的提醒"
                    setShowBadge(true)
                }
            )
        }.onFailure { AppLogger.e(TAG, "建通道失败: " + it.message) }
    }

    private fun build(
        context: Context,
        title: String,
        text: String,
        big: String,
        requestCode: Int
    ): Notification {
        val intent = Intent(context, Class.forName("mio.lock.kill.MainActivity"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(big))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
    }

    private fun notify(context: Context, id: Int, n: Notification) {
        ensureChannel(context)
        runCatching { manager(context).notify(id, n) }
            .onFailure { AppLogger.e(TAG, "通知失败: " + it.message) }
    }

    /** 拦截到可疑弹窗 */
    fun notifySuspect(context: Context, pkg: String, appName: String) {
        notify(
            context,
            ID_BASE + abs(pkg.hashCode()) % 100,
            build(
                context,
                "已拦截可疑弹窗",
                "$appName 已被强制停止",
                "$appName\n$pkg\n\n已被强制停止。若无障碍拦截面板没出现，点此进入处理。",
                ID_BASE
            )
        )
    }

    /** 隔离应用反复解冻超限 */
    fun notifyLimit(
        context: Context,
        pkg: String,
        appName: String,
        count: Int,
        deleted: Boolean
    ) {
        val title = if (deleted) "已强制删除顽固应用" else "顽固应用删除失败"
        val text = "$appName 被解冻 $count 次"
        notify(
            context,
            ID_BASE + 200 + abs(pkg.hashCode()) % 100,
            build(
                context,
                title,
                text,
                "$appName\n$pkg\n\n该应用在隔离期间被反复解冻 $count 次，" +
                    if (deleted) "已按规则强制删除。" else "自动删除失败，建议手动处理。",
                ID_BASE + 200
            )
        )
    }

    fun cancelAll(context: Context) {
        runCatching { manager(context).cancelAll() }
    }
}
