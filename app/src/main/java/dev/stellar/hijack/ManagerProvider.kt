package dev.stellar.hijack

import android.content.Context
import android.os.Bundle
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import roro.stellar.StellarProvider
import roro.stellar.server.StellarConfig
import java.io.File

class ManagerProvider : StellarProvider() {

    private val prefs by lazy { requireNotNull(context) { "context not attached" }.getSharedPreferences("manager", Context.MODE_PRIVATE) }
    private val gson by lazy { Gson() }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        when (method) {
            METHOD_GET_SHIZUKU_COMPAT -> {
                return Bundle().apply { putBoolean(KEY_SHIZUKU_COMPAT, true) }
            }

            METHOD_LOAD_CONFIG -> {
                val config = StellarConfig()
                config.shizukuCompatEnabled = true
                config.accessibilityAutoStart = false
                config.daemonEnabled = true
                prefs.getString(KEY_PACKAGES_JSON, null)?.let { json ->
                    runCatching {
                        config.packages = gson.fromJson(
                            json,
                            object : TypeToken<MutableMap<Int, StellarConfig.PackageEntry>>() {}.type
                        ) ?: mutableMapOf()
                    }
                }
                return Bundle().apply { putString(KEY_CONFIG_JSON, gson.toJson(config)) }
            }

            METHOD_SAVE_CONFIG -> {
                val json = extras?.getString(KEY_CONFIG_JSON) ?: return null
                runCatching {
                    val config = gson.fromJson(json, StellarConfig::class.java)
                    if (config != null) {
                        prefs.edit()
                            .putString(KEY_PACKAGES_JSON, gson.toJson(config.packages))
                            .putBoolean(KEY_DAEMON_ENABLED, config.daemonEnabled)
                            .apply()
                    }
                }
                return Bundle()
            }
            
            // ★ 新增：白名单读取
            METHOD_GET_WHITELIST -> {
                val list = prefs.getStringSet(KEY_WHITELIST, emptySet()) ?: emptySet()
                return Bundle().apply { putStringArray(KEY_WHITELIST, list.toTypedArray()) }
            }

            // ★ 新增：白名单保存
            METHOD_SAVE_WHITELIST -> {
                val list = extras?.getStringArray(KEY_WHITELIST) ?: return null
                prefs.edit().putStringSet(KEY_WHITELIST, list.toSet()).apply()
                return Bundle()
            }

            METHOD_SAVE_LOG -> {
                val line = arg ?: return null
                runCatching { appendLog(line) }
                return Bundle()
            }

            METHOD_GET_LOGS -> {
                return Bundle().apply { putStringArray(KEY_LOGS, readLogs().toTypedArray()) }
            }

            METHOD_CLEAR_LOGS -> {
                logFile().delete()
                return Bundle()
            }
        }
        if (extras == null) return null
        return super.call(method, arg, extras)
    }

    private fun logFile(): File = File(context!!.filesDir, "server.log")

    private fun appendLog(line: String) {
        synchronized(this) {
            val f = logFile()
            if (f.length() > 512 * 1024) {
                runCatching { f.renameTo(File(context!!.filesDir, "server.log.old")) }
                runCatching { f.delete() }
            }
            f.appendText(line + "\n")
        }
    }

    private fun readLogs(): List<String> {
        val f = logFile()
        if (!f.exists()) return emptyList()
        return f.readLines().takeLast(500)
    }

    companion object {
        const val METHOD_GET_SHIZUKU_COMPAT = "getShizukuCompat"
        const val KEY_SHIZUKU_COMPAT = "shizukuCompat"
        const val METHOD_LOAD_CONFIG = "loadConfig"
        const val METHOD_SAVE_CONFIG = "saveConfig"
        const val KEY_CONFIG_JSON = "configJson"
        const val KEY_PACKAGES_JSON = "packagesJson"
        const val KEY_DAEMON_ENABLED = "daemonEnabled"
        
        // ★ 新增白名单常量
        const val METHOD_GET_WHITELIST = "getWhitelist"
        const val METHOD_SAVE_WHITELIST = "saveWhitelist"
        const val KEY_WHITELIST = "whitelist"

        const val METHOD_SAVE_LOG = "saveLog"
        const val METHOD_GET_LOGS = "getLogs"
        const val METHOD_CLEAR_LOGS = "clearLogs"
        const val KEY_LOGS = "logs"
    }
}