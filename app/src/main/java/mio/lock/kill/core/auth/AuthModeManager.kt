package mio.lock.kill.core.auth

import android.content.Context
import android.content.pm.PackageManager
import mio.lock.kill.core.shell.ShizukuHelper
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

object AuthModeManager {

    private const val TAG = "AuthModeManager"
    private const val PREFS = "protection_prefs"
    private const val KEY_AUTH_MODE = "preferred_auth_mode"

    const val MODE_ROOT = "root"
    const val MODE_SHIZUKU = "shizuku"
    const val MODE_NONE = "none"

    /**
     * 获取用户偏好的拦截模式。
     * 首次访问时自动检测：有 Root → "root"，否则 "shizuku"。
     */
    fun getPreferred(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_AUTH_MODE, null)
        if (saved != null) return saved

        // 首次：自动检测
        val initial = if (isRootAvailable()) MODE_ROOT else MODE_SHIZUKU
        prefs.edit().putString(KEY_AUTH_MODE, initial).apply()
        AppLogger.i(TAG, "首次自动检测: 初始模式=$initial")
        return initial
    }

    fun setPreferred(context: Context, mode: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_AUTH_MODE, mode).apply()
        AppLogger.i(TAG, "用户切换模式: $mode")
    }

    /**
     * Root 是否可用。
     * 直接 fork su 进程检查，不依赖 MainActivity。
     */
    fun isRootAvailable(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec("su -c exit")
            process.waitFor() == 0
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Shizuku 是否可用。
     */
    fun isShizukuAvailable(): Boolean {
        return try {
            ShizukuHelper.isAvailable()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 解析出"实际用哪个"，用于 UI 显示。
     * 返回 "Root" / "Shizuku" / "None"
     */
    fun resolve(context: Context): String {
        val preferred = getPreferred(context)
        return when (preferred) {
            MODE_ROOT -> if (isRootAvailable()) "Root" else "None"
            MODE_SHIZUKU -> if (isShizukuAvailable()) "Shizuku" else "None"
            else -> "None"
        }
    }

    /**
     * 获取给 UI 显示的模式标签（基于偏好，不管可用性）
     */
    fun getDisplayLabel(context: Context): String {
        return when (getPreferred(context)) {
            MODE_ROOT -> "Root"
            MODE_SHIZUKU -> "Shizuku"
            else -> "None"
        }
    }
}