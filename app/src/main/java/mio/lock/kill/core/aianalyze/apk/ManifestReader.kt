package mio.lock.kill.core.aianalyze.apk

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object ManifestReader {

    /**
     * 从已安装的 APK（按包名）读取 manifest 信息，输出 JSON。
     */
    fun fromInstalled(context: Context, packageName: String): Pair<String, String>? {
        return try {
            val pm = context.packageManager
            val info = pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
            val appInfo = info.applicationInfo ?: return null
            val apkPath = appInfo.sourceDir
            val json = buildJson(context, info)
            json to apkPath
        } catch (e: Exception) {
            null
        }
    }

    private fun buildJson(context: Context, info: PackageInfo): String {
        val pm = context.packageManager
        val app = info.applicationInfo

        val permissions = JSONArray()
        info.requestedPermissions?.forEach { permissions.put(it) }

        val activities = JSONArray()
        val services = JSONArray()
        val receivers = JSONArray()

        // 用 PackageManager 查组件（需要 FLAG）
        try {
            val fullInfo = pm.getPackageInfo(
                info.packageName,
                PackageManager.GET_ACTIVITIES or
                PackageManager.GET_SERVICES or
                PackageManager.GET_RECEIVERS
            )
            fullInfo.activities?.forEach { activities.put(it.name) }
            fullInfo.services?.forEach { services.put(it.name) }
            fullInfo.receivers?.forEach { receivers.put(it.name) }
        } catch (_: Exception) {}

        return JSONObject().apply {
            put("package", info.packageName)
            put("versionName", info.versionName ?: "")
            put("versionCode", info.longVersionCode)
            put("appLabel", app?.loadLabel(pm)?.toString() ?: "")
            put("permissions", permissions)
            put("activities", activities)
            put("services", services)
            put("receivers", receivers)
        }.toString(2)
    }

    /**
     * 从外部 APK 文件读（用 PackageManager.getPackageArchiveInfo）。
     */
    fun fromApkFile(context: Context, apk: File): String? {
        return try {
            val pm = context.packageManager
            val flags = PackageManager.GET_PERMISSIONS or
                    PackageManager.GET_ACTIVITIES or
                    PackageManager.GET_SERVICES or
                    PackageManager.GET_RECEIVERS
            val info = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return null
            info.applicationInfo?.sourceDir = apk.absolutePath
            info.applicationInfo?.publicSourceDir = apk.absolutePath
            buildJson(context, info)
        } catch (e: Exception) {
            null
        }
    }
}
