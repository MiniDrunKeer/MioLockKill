package mio.lock.kill.core.protect

import android.content.Context
import android.net.Uri
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.io.File

/**
 * 悬浮球自定义图标存储。
 *
 * 相册返回的是 content:// 临时授权，进程重启后就失效了，
 * 所以选图之后立刻把图片拷进应用私有目录，之后只认文件的绝对路径。
 */
object RescueIconStore {

    private const val TAG = "IconStore"
    private const val DIR = "rescue_ball"
    private const val FILE = "icon.png"

    /** 把用户选的图拷进来，返回新路径；失败返回 null */
    fun importFrom(context: Context, uri: Uri): String? = runCatching {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val dst = File(dir, FILE)
        context.contentResolver.openInputStream(uri)?.use { input ->
            dst.outputStream().use { out -> input.copyTo(out) }
        } ?: return null
        AppLogger.i(TAG, "图标已导入: " + dst.absolutePath)
        dst.absolutePath
    }.getOrElse {
        AppLogger.e(TAG, "导入图标失败: " + it.message)
        null
    }

    fun current(context: Context): File = File(File(context.filesDir, DIR), FILE)
}
