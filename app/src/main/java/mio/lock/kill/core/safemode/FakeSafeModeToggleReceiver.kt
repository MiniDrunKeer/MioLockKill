package mio.lock.kill.core.safemode

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

class FakeSafeModeToggleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AppLogger.i("FakeSafeModeToggle", "收到 TOGGLE_SAFE_MODE 广播")
        FakeSafeModeManager.toggle(context)
    }
}