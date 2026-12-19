package mio.lock.kill.core.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.io.File
import java.io.FileOutputStream

/**
 * 壁纸保护管理器
 * - 用户从相册选壁纸 → 保存到 App 私有目录
 * - 用户从列表选一张作为"保护壁纸"
 * - 检测到壁纸被改时，用 WallpaperManager.setBitmap 改回
 */
object WallpaperProtectManager {

    private const val TAG = "WallpaperProtect"
    private const val PREFS = "auto_protect_prefs"
    private const val KEY_ENABLED = "wallpaper_protect_enabled"
    private const val KEY_SELECTED = "wallpaper_protect_selected"
    private const val WALLPAPER_DIR = "wallpapers"

    /**
     * 恢复结果
     */
    data class RestoreResult(
        val success: Boolean,
        val message: String,
        val wallIdBefore: Int = -1,
        val wallIdAfter: Int = -1
    )

    // ============================================================
    // 开关
    // ============================================================
    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        AppLogger.i(TAG, "壁纸保护: ${if (enabled) "开启" else "关闭"}")
    }

    // ============================================================
    // 壁纸目录
    // ============================================================
    private fun getWallpaperDir(context: Context): File {
        val dir = File(context.filesDir, WALLPAPER_DIR)
        if (!dir.exists()) {
            // ★ 修复：mkdirs 失败时给出提示
            if (!dir.mkdirs()) {
                AppLogger.w(TAG, "壁纸目录创建失败: ${dir.absolutePath}")
            }
        }
        return dir
    }

    fun listWallpapers(context: Context): List<File> {
        val dir = getWallpaperDir(context)
        return dir.listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in listOf("png", "jpg", "jpeg", "webp") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun addWallpaperFromUri(context: Context, uri: Uri): String? {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return null

            val fileName = "wallpaper_${System.currentTimeMillis()}.png"
            val targetFile = File(getWallpaperDir(context), fileName)

            FileOutputStream(targetFile).use { out ->
                inputStream.copyTo(out)
            }
            inputStream.close()

            AppLogger.i(TAG, "已添加壁纸: ${targetFile.absolutePath} (${targetFile.length()} 字节)")
            targetFile.absolutePath
        } catch (e: Exception) {
            AppLogger.e(TAG, "添加壁纸失败: ${e.message}")
            null
        }
    }

    fun deleteWallpaper(context: Context, path: String) {
        try {
            val file = File(path)
            if (file.exists()) file.delete()

            val selected = getSelectedWallpaperPath(context)
            if (selected == path) {
                setSelectedWallpaperPath(context, null)
                setEnabled(context, false)
            }
            AppLogger.i(TAG, "已删除壁纸: $path")
        } catch (e: Exception) {
            AppLogger.e(TAG, "删除壁纸失败: ${e.message}")
        }
    }

    // ============================================================
    // 选中壁纸
    // ============================================================
    fun getSelectedWallpaperPath(context: Context): String? {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED, null)
    }

    fun getSelectedWallpaperFile(context: Context): File? {
        val path = getSelectedWallpaperPath(context) ?: return null
        val file = File(path)
        return if (file.exists()) file else null
    }

    fun setSelectedWallpaperPath(context: Context, path: String?) {
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (path == null) editor.remove(KEY_SELECTED) else editor.putString(KEY_SELECTED, path)
        editor.apply()
        AppLogger.i(TAG, "选中壁纸: $path")
    }

    fun hasSelectedWallpaper(context: Context): Boolean {
        return getSelectedWallpaperFile(context) != null
    }

    fun loadSelectedBitmap(context: Context): Bitmap? {
        return try {
            val file = getSelectedWallpaperFile(context) ?: return null
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (e: Exception) {
            null
        }
    }

    // ============================================================
    // 恢复壁纸（WallpaperManager.setBitmap）
    // ============================================================

    /**
     * 旧 API 兼容：返回 Boolean
     */
    fun restoreProtectedWallpaper(context: Context): Boolean {
        return restoreProtectedWallpaperDetailed(context).success
    }

    /**
     * 新版 API：返回详细结果
     */
    fun restoreProtectedWallpaperDetailed(context: Context): RestoreResult {
        return try {
            val file = getSelectedWallpaperFile(context)
            if (file == null) {
                return RestoreResult(false, "未选择保护壁纸")
            }

            val wallIdBefore = try {
                WallpaperManager.getInstance(context).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
            } catch (e: Exception) { -1 }

            AppLogger.i(TAG, "开始恢复壁纸，wallIdBefore=$wallIdBefore，文件=${file.absolutePath}")

            val result = restoreViaWallpaperManager(context, file)

            if (!result.success) {
                return RestoreResult(false, result.message, wallIdBefore, -1)
            }

            val wallIdAfter = try {
                Thread.sleep(500)
                WallpaperManager.getInstance(context).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
            } catch (e: Exception) { -1 }

            AppLogger.i(TAG, "恢复后 wallIdAfter=$wallIdAfter")

            if (wallIdAfter != wallIdBefore && wallIdAfter > 0) {
                return RestoreResult(
                    true,
                    "壁纸恢复成功",
                    wallIdBefore,
                    wallIdAfter
                )
            } else {
                return RestoreResult(
                    false,
                    "命令执行了但壁纸未改变（wallId=$wallIdAfter）",
                    wallIdBefore,
                    wallIdAfter
                )
            }

        } catch (e: Exception) {
            AppLogger.e(TAG, "恢复壁纸异常: ${e.message}")
            RestoreResult(false, "恢复异常: ${e.message}")
        }
    }

    /**
     * WallpaperManager.setBitmap
     */
    private fun restoreViaWallpaperManager(context: Context, file: File): RestoreResult {
        return try {
            val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                ?: return RestoreResult(false, "无法解析保护壁纸")

            val wm = WallpaperManager.getInstance(context)
            wm.setBitmap(bitmap)
            AppLogger.i(TAG, "WallpaperManager.setBitmap 已调用")
            return RestoreResult(true, "WallpaperManager 已执行")
        } catch (e: Exception) {
            AppLogger.e(TAG, "WallpaperManager 失败: ${e.message}")
            return RestoreResult(false, "WallpaperManager 异常: ${e.message}")
        }
    }
}