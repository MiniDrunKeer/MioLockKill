package mio.lock.kill.core.scan

import android.content.Context

/**
 * 扫描配置。
 */
data class ScanConfig(
    val suspectPopupEnabled: Boolean = false,
    val suspectAction: String = "none",
    val suspectDelay: Int = 0,
    val confirmedAction: String = "force_uninstall",
    val confirmedDelay: Int = 0
) {
    companion object {
        const val ACTION_NONE = "none"
        const val ACTION_FORCE_UNINSTALL = "force_uninstall"
        const val DELAY_NONE = 0

        private const val PREFS_NAME = "mio_scan_prefs"
        private const val KEY_SUSPECT_POPUP = "suspect_popup_enabled"
        private const val KEY_SUSPECT_ACTION = "suspect_action"
        private const val KEY_SUSPECT_DELAY = "suspect_delay"
        private const val KEY_CONFIRMED_ACTION = "confirmed_action"
        private const val KEY_CONFIRMED_DELAY = "confirmed_delay"

        fun load(context: Context): ScanConfig {
            val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return ScanConfig(
                suspectPopupEnabled = p.getBoolean(KEY_SUSPECT_POPUP, false),
                suspectAction = p.getString(KEY_SUSPECT_ACTION, ACTION_NONE) ?: ACTION_NONE,
                suspectDelay = p.getInt(KEY_SUSPECT_DELAY, DELAY_NONE),
                confirmedAction = p.getString(KEY_CONFIRMED_ACTION, ACTION_FORCE_UNINSTALL)
                    ?: ACTION_FORCE_UNINSTALL,
                confirmedDelay = p.getInt(KEY_CONFIRMED_DELAY, DELAY_NONE)
            )
        }

        fun save(context: Context, config: ScanConfig) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_SUSPECT_POPUP, config.suspectPopupEnabled)
                .putString(KEY_SUSPECT_ACTION, config.suspectAction)
                .putInt(KEY_SUSPECT_DELAY, config.suspectDelay)
                .putString(KEY_CONFIRMED_ACTION, config.confirmedAction)
                .putInt(KEY_CONFIRMED_DELAY, config.confirmedDelay)
                .apply()
        }
    }
}
