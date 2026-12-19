package mio.lock.kill.core.virus

import android.content.Context
import android.util.Log

/**
 * 签名基线。
 *
 * 记录每个应用首次被看到时的签名。
 * 覆盖安装若换了签名，说明包被替换成了别人的版本，
 * 即使包名不变、病毒库没命中，也应当提示用户。
 */
object SignatureBaseline {

    private const val TAG = "SignatureBaseline"
    private const val PREFS = "virus_sig_baseline"

    /** 返回 true 表示签名发生了改变 */
    fun checkAndUpdate(context: Context, packageName: String, currentSha: String): Boolean {
        if (currentSha.isBlank()) return false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "sig_" + packageName
        val old = prefs.getString(key, null)

        if (old == null) {
            prefs.edit().putString(key, currentSha).apply()
            return false
        }
        if (old.equals(currentSha, ignoreCase = true)) return false

        Log.w(TAG, "签名变化: " + packageName + " " + old.take(12) + " -> " + currentSha.take(12))
        prefs.edit().putString(key, currentSha).apply()
        return true
    }

    fun forget(context: Context, packageName: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove("sig_" + packageName).apply()
    }
}
