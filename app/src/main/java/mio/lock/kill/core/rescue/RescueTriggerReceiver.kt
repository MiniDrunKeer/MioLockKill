package mio.lock.kill.core.rescue

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

class RescueTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "mio.lock.kill.RESCUE_TRIGGER") {
            AppLogger.i("RescueTrigger", "收到救援广播")
            RescueOverlay.show(context)
        }
    }
}
