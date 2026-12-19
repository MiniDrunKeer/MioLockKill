package dev.stellar.hijack

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CommandGuardReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val dialogIntent = Intent(context, CommandGuardActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtras(intent)
            if (!hasExtra("pkg")) putExtra("pkg", getStringExtra("packageName") ?: "未知应用")
            if (!hasExtra("cmd")) putExtra("cmd", getStringExtra("command") ?: "")
        }
        context.startActivity(dialogIntent)
    }
}
