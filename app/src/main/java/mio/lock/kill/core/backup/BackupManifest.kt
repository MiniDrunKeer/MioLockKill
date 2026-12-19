package mio.lock.kill.core.backup

import org.json.JSONObject

data class BackupManifest(
    val appVersion: String,
    val versionCode: Int,
    val packageName: String,
    val androidVersion: String,
    val deviceModel: String,
    val createdAt: Long,
    val prefsCount: Int,
    val includeWorkDir: Boolean,
) {
    fun toJson(): String = JSONObject().apply {
        put("appVersion", appVersion)
        put("versionCode", versionCode)
        put("packageName", packageName)
        put("androidVersion", androidVersion)
        put("deviceModel", deviceModel)
        put("createdAt", createdAt)
        put("prefsCount", prefsCount)
        put("includeWorkDir", includeWorkDir)
    }.toString(2)

    companion object {
        fun fromJson(s: String): BackupManifest? = try {
            val o = JSONObject(s)
            BackupManifest(
                appVersion = o.optString("appVersion"),
                versionCode = o.optInt("versionCode"),
                packageName = o.optString("packageName"),
                androidVersion = o.optString("androidVersion"),
                deviceModel = o.optString("deviceModel"),
                createdAt = o.optLong("createdAt"),
                prefsCount = o.optInt("prefsCount"),
                includeWorkDir = o.optBoolean("includeWorkDir"),
            )
        } catch (e: Exception) { null }
    }
}
