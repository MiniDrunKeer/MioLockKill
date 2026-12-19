package mio.lock.kill.core.keepalive

import android.content.Context
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.io.File

object KeepAliveConfigExporter {

    private const val TAG = "KeepAliveConfigExporter"

    fun configFileName(scope: KeepAliveManager.Scope) = "keep_alive_${scope.id}.conf"

    fun configFile(context: Context, scope: KeepAliveManager.Scope): File =
        File(context.filesDir, configFileName(scope))

    fun flagsFileName() = "keep_alive_flags.sh"
    fun flagsFile(context: Context): File = File(context.filesDir, flagsFileName())

    fun export(context: Context, scope: KeepAliveManager.Scope) {
        try {
            val appPrefs = context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)
            val protectPrefs = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)

            val isFull = protectPrefs.getBoolean("full_protection", false)
            val modeKey = if (isFull) "trigger_full" else "trigger_normal"
            val modes = appPrefs.getStringSet("${modeKey}_modes", null) ?: emptySet()
            val clickCount = appPrefs.getInt("${modeKey}_count", if (isFull) 5 else 3)
            val actions = appPrefs.getStringSet("${modeKey}_actions", null) ?: setOf("disable")

            val protectedPkg = protectPrefs.getString("protection_last_pkg", "") ?: ""

            val builtin = protectPrefs.getStringSet("builtin_whitelist", emptySet()) ?: emptySet()
            val user = protectPrefs.getStringSet("user_whitelist", emptySet()) ?: emptySet()
            val removedBuiltin = protectPrefs.getStringSet("removed_builtin_whitelist", emptySet()) ?: emptySet()

            val whitelist = ((builtin - removedBuiltin) + user + context.packageName).filter { it.isNotBlank() }.toSet()

            val keyVibrate = appPrefs.getBoolean("key_vibrate_feedback", false)
            val showBlockEffect = appPrefs.getBoolean("show_block_effect", true)
            val blockVolume = appPrefs.getBoolean("block_volume", true)

            val sb = StringBuilder()
            sb.appendLine("# 澪御极强保活配置（自动生成）")
            sb.appendLine("SELF_PKG=\"${context.packageName}\"")
            sb.appendLine("MODE=${if (isFull) "full" else "normal"}")
            sb.appendLine("PROTECTED_PKG=\"$protectedPkg\"")
            sb.appendLine("CLICK_COUNT=$clickCount")
            sb.appendLine("TRIGGER_MODES=\"${modes.joinToString(",")}\"")
            sb.appendLine("ACTIONS=\"${actions.joinToString(",")}\"")
            sb.appendLine("KEY_VIBRATE=${if (keyVibrate) 1 else 0}")
            sb.appendLine("SHOW_BLOCK_EFFECT=${if (showBlockEffect) 1 else 0}")
            sb.appendLine("BLOCK_VOLUME=${if (blockVolume) 1 else 0}")
            sb.appendLine("A11Y_COMPONENT=\"${context.packageName}/mio.lock.kill.MyAccessibilityService\"")
            sb.appendLine("WHITELIST=\"${whitelist.joinToString(":")}\"")

            val file = configFile(context, scope)
            file.writeText(sb.toString())
            file.setReadable(true, false)

            AppLogger.i(TAG, "[${scope.id}] 配置导出: ${file.absolutePath} (${file.length()}字节, 白名单${whitelist.size}个)")

            // ★ 额外导出 flags
            exportFlags(context, scope)
        } catch (e: Exception) {
            AppLogger.e(TAG, "[${scope.id}] 导出失败: ${e.message}")
        }
    }

    /**
     * 导出"通知栏/悬浮窗保活"开关状态，供 daemon 检测 Service 用
     */
    private fun exportFlags(context: Context, scope: KeepAliveManager.Scope) {
        try {
            val appPrefs = context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)
            val notifEnabled = appPrefs.getBoolean("notification_keep_alive", false)
            val floatEnabled = appPrefs.getBoolean("floating_keep_alive", false)

            val content = buildString {
                appendLine("NOTIF_KEEP_ALIVE=$notifEnabled")
                appendLine("FLOAT_KEEP_ALIVE=$floatEnabled")
            }

            val file = flagsFile(context)
            file.writeText(content)
            file.setReadable(true, false)

            AppLogger.i(TAG, "[${scope.id}] flags 导出: notif=$notifEnabled, float=$floatEnabled")
        } catch (e: Exception) {
            AppLogger.e(TAG, "[${scope.id}] flags 导出失败: ${e.message}")
        }
    }
}