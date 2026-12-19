package mio.lock.kill.core.app

import android.content.Context

/**
 * 首次赞助提示的显示状态。
 *
 * 只在首次启动时弹一次，之后不再打扰。
 */
object SponsorPromptStore {

    private const val PREFS = "sponsor_prompt"
    private const val KEY_SHOWN = "shown"

    fun shouldShow(context: Context): Boolean =
        !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOWN, false)

    fun markShown(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOWN, true)
            .apply()
    }

    fun reset(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SHOWN)
            .apply()
    }
}
