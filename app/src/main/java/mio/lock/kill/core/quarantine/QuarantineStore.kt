package mio.lock.kill.core.quarantine

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import org.json.JSONArray
import org.json.JSONObject

object QuarantineStore {
    private const val TAG = "QuarantineStore"
    private const val PREFS = "quarantine_store"
    private const val KEY_LIST = "list"

    data class QuarantinedApp(
        val packageName: String, val appName: String,
        val reason: String, val quarantinedAt: Long
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("packageName", packageName); put("appName", appName)
            put("reason", reason); put("quarantinedAt", quarantinedAt)
        }
        companion object {
            fun fromJson(o: JSONObject) = QuarantinedApp(
                o.optString("packageName", ""), o.optString("appName", ""),
                o.optString("reason", ""), o.optLong("quarantinedAt", 0L)
            )
        }
    }

    fun load(context: Context): List<QuarantinedApp> {
        return try {
            val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_LIST, null) ?: return emptyList()
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> QuarantinedApp.fromJson(o) } }
        } catch (e: Exception) { emptyList() }
    }

    fun add(context: Context, app: QuarantinedApp) {
        if (isProtected(context, app.packageName)) return
        val list = load(context).toMutableList()
        if (list.any { it.packageName == app.packageName }) return
        list.add(0, app); save(context, list)
    }

    fun remove(context: Context, pkg: String) {
        val list = load(context).toMutableList()
        list.removeAll { it.packageName == pkg }
        save(context, list)
    }

    fun contains(context: Context, pkg: String) = load(context).any { it.packageName == pkg }

    private fun isProtected(context: Context, pkg: String): Boolean {
        if (pkg.isBlank() || pkg == context.packageName) return true
        val pm = context.packageManager
        try {
            val info = pm.getApplicationInfo(pkg, 0)
            if ((info.flags and ApplicationInfo.FLAG_SYSTEM) != 0) return true
            if ((info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0) return true
        } catch (e: Exception) { return true }
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_HOME)
            val list = if (android.os.Build.VERSION.SDK_INT >= 33)
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            else @Suppress("DEPRECATION") pm.queryIntentActivities(intent, 0)
            if (list.any { it.activityInfo.packageName == pkg }) return true
        } catch (_: Exception) {}
        return false
    }

    private fun save(context: Context, list: List<QuarantinedApp>) {
        val arr = JSONArray(); list.forEach { arr.put(it.toJson()) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LIST, arr.toString()).apply()
    }
}
