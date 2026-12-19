package mio.lock.kill.core.notice

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import mio.lock.kill.MainActivity
import mio.lock.kill.core.net.YunjuApi
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object NoticeCenter {

    private const val TAG = "NoticeCenter"
    private const val CHANNEL_ID = "mio_notice_channel"
    private const val CHANNEL_NAME = "通知提醒"
    private const val NOTIF_ID = 9201
    private const val PREFS = "notice_center_prefs"
    private const val KEY_LAST_STAMP = "last_seen_stamp"
    private const val KEY_ACK = "acked_ids"

    private val _unread = MutableStateFlow(0)
    val unread: StateFlow<Int> = _unread

    fun unreadCount(): Int = _unread.value
    fun hasUnread(): Boolean = _unread.value > 0

    fun refresh(context: Context): List<YunjuApi.NoticeItem> {
        val app = context.applicationContext
        val list = runCatching { YunjuApi.noticeList() }
            .onFailure { AppLogger.e(TAG, "pull failed: " + it.message) }
            .getOrDefault(emptyList())
        if (list.isEmpty()) return emptyList()

        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastStamp = prefs.getLong(KEY_LAST_STAMP, 0L)
        val acked = prefs.getStringSet(KEY_ACK, emptySet()) ?: emptySet()

        val unreadItems = list.filter { !it.read && it.id !in acked }
        _unread.value = unreadItems.size

        val fresh = unreadItems.filter { it.stamp > lastStamp }
        if (fresh.isNotEmpty()) {
            AppLogger.i(TAG, "new " + fresh.size + ", unread " + unreadItems.size)
            notifyNew(app, fresh.first(), unreadItems.size)
            prefs.edit().putLong(KEY_LAST_STAMP, fresh.maxOf { it.stamp }).apply()
        } else if (unreadItems.isEmpty()) {
            cancelNotification(app)
        }
        return list
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        mgr.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
                description = "应用公告与系统通知"
                enableVibration(true)
                setShowBadge(true)
            }
        )
    }

    private fun notifyNew(context: Context, item: YunjuApi.NoticeItem, unread: Int) {
        ensureChannel(context)
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("open_notice", true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val preview = item.content.lineSequence()
            .firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            .ifBlank { item.title }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(
                if (unread > 1) "MioLockKill · " + unread + " 条新通知" else "MioLockKill"
            )
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.content))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) builder.setNumber(unread)
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(NOTIF_ID, builder.build())
    }

    private fun cancelNotification(context: Context) {
        runCatching {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.cancel(NOTIF_ID)
        }
    }

    fun markAllRead(context: Context, items: List<YunjuApi.NoticeItem>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val acked = (prefs.getStringSet(KEY_ACK, emptySet()) ?: emptySet()).toMutableSet()
        acked += items.map { it.id }
        prefs.edit()
            .putStringSet(KEY_ACK, acked)
            .putLong(KEY_LAST_STAMP, items.maxOfOrNull { it.stamp } ?: System.currentTimeMillis())
            .apply()
        _unread.value = 0
        cancelNotification(context)
    }

    fun markRead(context: Context, id: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val acked = (prefs.getStringSet(KEY_ACK, emptySet()) ?: emptySet()).toMutableSet()
        acked += id
        prefs.edit().putStringSet(KEY_ACK, acked).apply()
        _unread.value = (_unread.value - 1).coerceAtLeast(0)
        if (_unread.value == 0) cancelNotification(context)
    }
}
