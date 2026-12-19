package mio.lock.kill.ui.common.onboarding

import android.content.Context
import android.content.Intent
import android.net.Uri

object OnboardingCommon {

    fun uninstallViaSystem(context: Context, pkg: String) {
        try {
            val intent = Intent(Intent.ACTION_DELETE).apply {
                data = Uri.parse("package:$pkg")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    fun isInstalled(context: Context, pkg: String): Boolean =
        try {
            context.packageManager.getApplicationInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }

    fun appLabel(context: Context, pkg: String): String =
        try {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            pkg
        }
}
