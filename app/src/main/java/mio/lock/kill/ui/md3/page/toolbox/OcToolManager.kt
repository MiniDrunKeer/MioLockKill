package mio.lock.kill.ui.md3.page.toolbox

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

/**
 * OC Tool 的下载与安装。
 *
 * 支持断点续传：下载中写入 .part 文件并记录已下载字节数，
 * 中断后重新调用 download() 会带 Range 头从断点继续。
 */
object OcToolManager {

    private const val TAG = "OcToolManager"

    /** 目标包名，用于判断是否已安装 */
    const val PACKAGE_NAME = "com.oc.oc_box"

    /**
     * 第三方合作 app 的下载地址。
     *
     * ★ 这是第三方合作 app（OC Box），不属于本项目，
     *   本项目只提供入口，不提供、不分发、不背书其内容。
     *   开源版本不内置任何下载地址，需要的话请自行到发布方获取。
     *
     * 注意：targetSdk 37 默认禁止明文 HTTP，地址必须是 https。
     */
    const val DOWNLOAD_URL = ""

    /** 备用地址（开源版本同样留空） */
    private const val DOWNLOAD_URL_FALLBACK = ""
    private const val APK_NAME = "oc_box.apk"
    private const val PART_NAME = "oc_box.apk.part"

    /** 是否已安装 OC Box */
    fun isInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(PACKAGE_NAME, 0)
        true
    }.getOrDefault(false)

    /** 已安装则拉起，返回是否成功 */
    fun launch(context: Context): Boolean = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(PACKAGE_NAME)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    /** APK 完整文件位置（放在 external_files 根目录，MyFileProvider 可直接暴露） */
    fun apkFile(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, APK_NAME)

    /** 未完成的分片文件位置 */
    fun partFile(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, PART_NAME)

    /** 已下载字节数（用于恢复进度显示） */
    fun downloadedBytes(context: Context): Long = partFile(context).let {
        if (it.exists()) it.length() else 0L
    }

    data class Progress(
        val downloaded: Long,
        val total: Long,
        /** 0f..1f；总量未知时为 -1 */
        val fraction: Float,
        val speedBytesPerSec: Long
    )

    /**
     * 断点续传下载。
     *
     * @param onProgress 进度回调（在调用协程的调度器上）
     * @param isCancelled 返回 true 时中断下载，已下载内容保留以便续传
     * @return 下载完成的 APK 文件；被取消或失败返回 null
     */
    suspend fun download(
        context: Context,
        onProgress: (Progress) -> Unit,
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.IO) {
        // 开源版本不内置第三方合作 app 的下载地址
        if (DOWNLOAD_URL.isBlank()) {
            Log.w(TAG, "DOWNLOAD_URL 为空：开源版本不提供第三方合作 app 下载")
            return@withContext null
        }

        val part = partFile(context)
        val apk = apkFile(context)
        part.parentFile?.mkdirs()

        var existing = if (part.exists()) part.length() else 0L
        var conn: HttpURLConnection? = null

        try {
            conn = (URL(DOWNLOAD_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                // 关键：带 Range 头实现续传
                if (existing > 0) {
                    setRequestProperty("Range", "bytes=$existing-")
                }
                setRequestProperty("User-Agent", "MioLockKill-OcTool")
            }

            val code = conn.responseCode
            Log.i(TAG, "HTTP $code, 已有 $existing 字节")

            if (code == HttpURLConnection.HTTP_OK) {
                // 服务端不支持 Range，只能从头下
                existing = 0L
                if (part.exists()) part.delete()
            } else if (code != HttpURLConnection.HTTP_PARTIAL) {
                val reason = "服务器返回 HTTP $code"
                Log.e(TAG, "下载失败：$reason")
                lastError = reason
                return@withContext null
            }

            val contentLength = conn.contentLengthLong
            val total = when {
                code == HttpURLConnection.HTTP_PARTIAL && contentLength > 0 -> existing + contentLength
                contentLength > 0 -> contentLength
                else -> -1L
            }

            conn.inputStream.use { input ->
                RandomAccessFile(part, "rw").use { raf ->
                    raf.seek(existing)
                    var downloaded = existing
                    val buffer = ByteArray(64 * 1024)
                    var lastTick = System.currentTimeMillis()
                    var lastBytes = downloaded

                    while (true) {
                        if (isCancelled()) {
                            Log.i(TAG, "用户取消，已保留 $downloaded 字节用于续传")
                            return@withContext null
                        }
                        val read = input.read(buffer)
                        if (read == -1) break
                        raf.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastTick >= 200) {
                            val speed = ((downloaded - lastBytes) * 1000L) / (now - lastTick)
                            onProgress(
                                Progress(
                                    downloaded = downloaded,
                                    total = total,
                                    fraction = if (total > 0) (downloaded.toFloat() / total) else -1f,
                                    speedBytesPerSec = speed
                                )
                            )
                            lastTick = now
                            lastBytes = downloaded
                        }
                    }

                    onProgress(
                        Progress(
                            downloaded = downloaded,
                            total = if (total > 0) total else downloaded,
                            fraction = 1f,
                            speedBytesPerSec = 0
                        )
                    )
                }
            }

            // 下载完成，转正
            if (apk.exists()) apk.delete()
            val ok = part.renameTo(apk)
            if (!ok) {
                part.copyTo(apk, overwrite = true)
                part.delete()
            }
            apk
        } catch (e: Exception) {
            val reason = when (e) {
                is javax.net.ssl.SSLException ->
                    "TLS 连接失败（${e.message}）"
                is java.net.UnknownHostException ->
                    "无法解析下载域名，请检查网络或 DNS"
                is java.net.SocketTimeoutException ->
                    "连接超时，请检查网络后重试"
                is java.net.ConnectException ->
                    "无法连接服务器（${e.message}）"
                else -> "${e.javaClass.simpleName}: ${e.message}"
            }
            Log.e(TAG, "下载异常：$reason", e)
            lastError = reason
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /** 最近一次失败原因，供界面展示 */
    @Volatile
    var lastError: String? = null
        private set

    /** 是否已获得「安装未知应用」权限 */
    fun canInstallPackages(context: Context): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    /**
     * 跳转到本应用的「安装未知应用」授权页面。
     *
     * 注意：这是系统设置页，无法用普通运行时权限弹窗申请，
     * 必须引导用户手动开启。用户授权后返回即可继续安装。
     */
    fun requestInstallPermission(context: Context): Boolean = runCatching {
        val pkgUri = Uri.parse("package:${context.packageName}")
        val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri)
        } else {
            Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrElse {
        Log.e(TAG, "无法打开安装权限设置页", it)
        // 兜底：打开本应用详情页
        runCatching {
            val intent = Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /**
     * 触发系统安装。
     * 用本应用已有的 MyFileProvider 暴露文件（authorities = ${packageName}.fileprovider）。
     */
    fun install(context: Context): Boolean = runCatching {
        val apk = apkFile(context)
        if (!apk.exists() || apk.length() == 0L) {
            lastError = "安装包不存在或为空，请重新下载"
            Log.e(TAG, "APK 不存在或为空: ${apk.absolutePath}")
            return false
        }
        Log.i(TAG, "安装包 ${apk.absolutePath}, ${apk.length()} 字节")

        // ★ 必须用自己的 MyFileProvider（它会映射 external_files 根），
        // 不能用 androidx 的 FileProvider.getUriForFile——那个需要额外的 <provider> 声明。
        val uri: Uri = mio.lock.kill.MyFileProvider.getUriForFile(context, apk)
        Log.i(TAG, "content uri = $uri")

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // 部分 ROM（ColorOS/MIUI）要求这两个标志位才允许跨应用读取
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }

        // 显式把读权限授给可能的安装器，兜底解决“无法拉起安装程序”
        runCatching {
            context.grantUriPermission(
                "com.android.packageinstaller", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            context.grantUriPermission(
                "com.google.android.packageinstaller", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            context.grantUriPermission(
                "com.android.permissioncontroller", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        context.startActivity(intent)
        true
    }.getOrElse {
        lastError = when (it) {
            is android.content.ActivityNotFoundException ->
                "找不到安装程序，请确认系统允许安装外部 APK"
            is IllegalArgumentException ->
                "文件路径不被允许暴露：${it.message}"
            else -> "${it.javaClass.simpleName}: ${it.message}"
        }
        Log.e(TAG, "拉起安装失败：$lastError", it)
        false
    }

    /** 清理已下载文件 */
    fun clear(context: Context) {
        runCatching { apkFile(context).delete() }
        runCatching { partFile(context).delete() }
    }

    /** 字节数格式化 */
    fun formatBytes(bytes: Long): String = when {
        bytes >= 1024L * 1024 * 1024 -> String.format("%.2f GB", bytes / 1024.0 / 1024 / 1024)
        bytes >= 1024L * 1024 -> String.format("%.1f MB", bytes / 1024.0 / 1024)
        bytes >= 1024 -> String.format("%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
