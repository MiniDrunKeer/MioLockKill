package mio.lock.kill.core.protect

import android.content.Context
import android.os.Environment
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 防护链路的落盘日志。
 *
 * 无障碍浮层跑在系统进程侧，logcat 里经常看不到，
 * 出问题又必须能查。这里统一下到共享目录，
 * 用文件管理器就能打开。
 */
object ProtectLog {

    private const val FILE_NAME = "protect.log"
    private const val MAX_BYTES = 256 * 1024L

    @Volatile
    private var cached: File? = null

    private fun file(context: Context): File? {
        cached?.let { return it }
        val f = runCatching {
            val dir = context.getExternalFilesDir(null)
                ?: File(Environment.getExternalStorageDirectory(), "Download")
            File(dir, FILE_NAME)
        }.getOrNull() ?: return null
        cached = f
        return f
    }

    fun log(context: Context, tag: String, msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        val line = "[$ts][$tag] $msg"
        runCatching {
            val f = file(context) ?: return
            if (f.exists() && f.length() > MAX_BYTES) {
                f.delete()
            }
            f.appendText(line + "\n")
        }
        // 同时打 logcat，方便抓
        runCatching { android.util.Log.i("MioProtect", "[$tag] $msg") }
    }

    fun path(context: Context): String = file(context)?.absolutePath ?: "(不可用)"

    fun read(context: Context): String = runCatching {
        file(context)?.takeIf { it.exists() }?.readText() ?: ""
    }.getOrDefault("")

    fun clear(context: Context) {
        runCatching { file(context)?.delete() }
    }
}
