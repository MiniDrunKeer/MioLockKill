package dev.stellar.hijack

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import kotlin.concurrent.thread

class PairingReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REPLY) return

        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val code = results.getCharSequence(KEY_CODE)?.toString()?.trim().orEmpty()
        val port = intent.getIntExtra(EXTRA_PORT, -1)

        val appContext = context.applicationContext
        val pending = goAsync()

        thread(name = "pairing-reply") {
            try {
                if (code.length != 6 || port !in 1..65535) {
                    PairingNotifier.postResult(appContext, false, "配对码是六位数字，端口 $port")
                    return@thread
                }
                val takeover = Takeover(appContext)
                val ok = takeover.pairSync(code, port) { }
                PairingNotifier.postResult(appContext, ok, if (ok) "端口 $port" else "端口 $port，检查配对码后重试")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REPLY = "dev.stellar.hijack.action.PAIRING_REPLY"
        const val KEY_CODE = "pairing_code"
        const val EXTRA_PORT = "port"
    }
}
