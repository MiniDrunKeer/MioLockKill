package dev.stellar.hijack

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput

object PairingNotifier {
    private const val CHANNEL_ID = "pairing"
    private const val NOTIFICATION_ID = 1001

    private fun getManager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            getManager(context).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "配对", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    /** 发送“正在搜索”状态的通知（带转圈动画） */
    fun postSearching(context: Context) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_sync) // 可以换成你自己的图标
            .setContentTitle("正在搜索配对服务…")
            .setContentText("请保持在无线调试页面，等待发现配对端口")
            .setOngoing(true)
            .setProgress(0, 0, true) // 显示转圈
            .build()
        getManager(context).notify(NOTIFICATION_ID, notification)
    }

    /** 搜到端口后，直接更新原通知为“输入框” */
    fun postPrompt(context: Context, port: Int) {
        ensureChannel(context)
        val remoteInput = RemoteInput.Builder(PairingReceiver.KEY_CODE).setLabel("六位配对码").build()
        val replyIntent = Intent(context, PairingReceiver::class.java)
            .setAction(PairingReceiver.ACTION_REPLY)
            .putExtra(PairingReceiver.EXTRA_PORT, port)
        
        val replyPending = PendingIntent.getBroadcast(
            context, 0, replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val action = NotificationCompat.Action.Builder(0, "输入配对码", replyPending)
            .addRemoteInput(remoteInput)
            .build()
            
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info) 
            .setContentTitle("发现配对服务（$port）")
            .setContentText("点下方按钮，在通知栏直接输入配对码")
            .setAutoCancel(true)
            .setOngoing(false)
            .addAction(action)
            .build()
            
        // 依然是 NOTIFICATION_ID，直接覆盖原来的“正在搜索”
        getManager(context).notify(NOTIFICATION_ID, notification)
    }

    /** 配对结果（成功/失败）更新 */
    fun postResult(context: Context, ok: Boolean, detail: String) {
        ensureChannel(context)
        val notification: Notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (ok) "配对成功" else "配对失败")
            .setContentText(detail)
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
        getManager(context).notify(NOTIFICATION_ID, notification)
    }

    fun cancel(context: Context) {
        getManager(context).cancel(NOTIFICATION_ID)
    }
}