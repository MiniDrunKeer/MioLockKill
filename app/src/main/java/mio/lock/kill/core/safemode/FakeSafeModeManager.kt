package mio.lock.kill.core.safemode

import android.content.Context
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

object FakeSafeModeManager {

    private const val TAG = "FakeSafeMode"
    private const val PREFS = "protection_prefs"
    private const val KEY_ENABLED = "fake_safe_mode_enabled"

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun toggle(context: Context) {
        if (isEnabled(context)) {
            disable(context)
        } else {
            enable(context)
        }
    }

    fun enable(context: Context) {
        AppLogger.i(TAG, "========== 开启伪安全模式 ==========")
        setEnabled(context, true)

        try {
            FakeSafeModeService.start(context)
        } catch (e: Exception) {
            AppLogger.e(TAG, "启动 Service 失败: ${e.message}")
        }

        FakeSafeModeScriptSync.syncAndEnable(context)
        AppLogger.i(TAG, "伪安全模式已开启")
    }

    fun disable(context: Context) {
        AppLogger.i(TAG, "========== 关闭伪安全模式 ==========")
        setEnabled(context, false)

        try {
            FakeSafeModeService.stop(context)
        } catch (e: Exception) {
            AppLogger.e(TAG, "停止 Service 失败: ${e.message}")
        }

        FakeSafeModeScriptSync.disable(context)
        AppLogger.i(TAG, "伪安全模式已关闭")
    }
}