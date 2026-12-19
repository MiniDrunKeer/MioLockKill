package mio.lock.kill.ui.common.viewmodel.protect

import org.json.JSONObject

data class AutoProtectRecord(
    val packageName: String,
    val appName: String,
    val reason: String,
    val timestamp: Long,
    val success: Boolean,
    val actionLabels: String,
    val userChoice: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("packageName", packageName)
        put("appName", appName)
        put("reason", reason)
        put("timestamp", timestamp)
        put("success", success)
        put("actionLabels", actionLabels)
        put("userChoice", userChoice)
    }
    companion object {
        fun fromJson(o: JSONObject) = AutoProtectRecord(
            packageName = o.optString("packageName", ""),
            appName = o.optString("appName", ""),
            reason = o.optString("reason", ""),
            timestamp = o.optLong("timestamp", 0L),
            success = o.optBoolean("success", false),
            actionLabels = o.optString("actionLabels", ""),
            userChoice = o.optString("userChoice", "")
        )
    }
}
