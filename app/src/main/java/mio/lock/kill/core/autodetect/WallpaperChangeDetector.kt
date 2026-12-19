package mio.lock.kill.core.autodetect

import android.app.WallpaperManager
import android.content.Context
import mio.lock.kill.core.wallpaper.WallpaperProtectManager
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 壁纸变化检测。
 *
 * 每次调用对比当前壁纸 ID 和上一次的 ID：
 * - 变化时，若保护开启 → 立即恢复
 * - 保护未开 → 上报可疑应用（前台包名）
 */
class WallpaperChangeDetector(context: Context) {

    private companion object {
        const val TAG = "WallpaperChangeDetector"
    }

    private val appContext = context.applicationContext

    private var lastWallpaperId = -1

    /**
     * 初始化：记录当前壁纸 ID。
     */
    fun init() {
        try {
            val wm = WallpaperManager.getInstance(appContext)
            lastWallpaperId = wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
            AppLogger.i(TAG, "初始壁纸 ID: $lastWallpaperId")
        } catch (e: Exception) {
            AppLogger.e(TAG, "壁纸 ID 初始化失败: ${e.message}")
        }
    }

    /**
     * 执行一次检测。
     *
     * @param selfPackage 自己的包名
     * @param getForegroundPackage 获取当前前台包名
     * @param isWhitelisted 白名单
     * @param isSystemApp 系统应用
     * @param onDetected (pkg, reason) 回调
     */
    fun detect(
        selfPackage: String,
        getForegroundPackage: () -> String?,
        isWhitelisted: (String) -> Boolean,
        isSystemApp: (String) -> Boolean,
        onDetected: (pkg: String, reason: String) -> Unit
    ) {
        try {
            val wm = WallpaperManager.getInstance(appContext)
            val currentId = wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM)

            if (lastWallpaperId == -1) {
                lastWallpaperId = currentId
                return
            }

            if (currentId == lastWallpaperId) return

            AppLogger.w(TAG, "壁纸变化: $lastWallpaperId → $currentId")
            lastWallpaperId = currentId

            // 保护开启 → 恢复
            if (WallpaperProtectManager.isEnabled(appContext)) {
                AppLogger.i(TAG, "壁纸保护已开启，自动恢复")
                Thread {
                    val result = WallpaperProtectManager.restoreProtectedWallpaperDetailed(appContext)
                    if (result.success) {
                        try {
                            val wm2 = WallpaperManager.getInstance(appContext)
                            lastWallpaperId = wm2.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
                        } catch (e: Exception) {}
                        AppLogger.i(TAG, "✓ 壁纸已恢复: ${result.message} (wallId: ${result.wallIdBefore} → ${result.wallIdAfter})")
                    } else {
                        AppLogger.e(TAG, "✗ 壁纸恢复失败: ${result.message} (wallId: ${result.wallIdBefore} → ${result.wallIdAfter})")
                    }
                }.start()
                return
            }

            // 保护未开 → 上报前台应用
            val suspect = getForegroundPackage()
            if (suspect.isNullOrEmpty()) return
            if (suspect == selfPackage) return
            if (isWhitelisted(suspect)) return
            if (isSystemApp(suspect)) return

            onDetected(suspect, "壁纸被修改")
        } catch (e: Exception) {
            AppLogger.e(TAG, "壁纸检测异常: ${e.message}")
        }
    }
}