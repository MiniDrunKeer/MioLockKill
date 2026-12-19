package mio.lock.kill.ui.miuix.page.update.component

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.MyFileProvider
import mio.lock.kill.ui.common.data.UpdateInfo
import mio.lock.kill.ui.common.toast.MioToasterHolder
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.io.File

@Composable
fun MiuixUpdateDialog(
    info: UpdateInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = MiuixTheme.colorScheme

    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var downloadedBytes by remember { mutableStateOf(0L) }
    var totalBytes by remember { mutableStateOf(0L) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }

    val existingApk = remember(info.version) {
        findDownloadedApk(context, info.version)
    }
    if (existingApk != null) {
        downloadedFile = existingApk
        progress = 1f
    }

    WindowDialog(
        show = true,
        title = "发现新版本 ${info.version}",
        onDismissRequest = { if (!downloading) onDismiss() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("更新内容：", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(
                info.updateLog.ifBlank { "暂无更新说明" },
                fontSize = 13.sp,
                color = colorScheme.onSurface.copy(alpha = 0.6f)
            )

            if (downloading) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = progress,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "${(progress * 100).toInt()}%  (${formatSize(downloadedBytes)} / ${formatSize(totalBytes)})",
                    fontSize = 12.sp,
                    color = colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }

            Spacer(Modifier.height(8.dp))

            val file = downloadedFile
            if (file != null && file.exists()) {
                Button(
                    onClick = { installApk(context, file) },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                ) { Text("立即安装") }
            } else {
                Button(
                    onClick = {
                        if (info.downloadUrl.isBlank()) {
                            MioToasterHolder.show("下载链接为空")
                        } else {
                            downloading = true
                            startDownloadWithProgress(
                                context = context,
                                url = info.downloadUrl,
                                version = info.version,
                                onProgress = { p, d, t ->
                                    progress = p
                                    downloadedBytes = d
                                    totalBytes = t
                                },
                                onComplete = { f ->
                                    downloading = false
                                    downloadedFile = f
                                    progress = 1f
                                },
                                onError = { msg ->
                                    downloading = false
                                    MioToasterHolder.error("下载失败：$msg")
                                }
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp,
                    enabled = !downloading
                ) { Text(if (downloading) "下载中..." else "直接下载") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    text = "稍后",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    minWidth = 0.dp,
                    enabled = !downloading
                )
            }
        }
    }
}

private fun findDownloadedApk(context: Context, version: String): File? {
    val f = File(context.getExternalFilesDir(null), "MioLockKill-$version.apk")
    return if (f.exists() && f.length() > 0) f else null
}

private fun startDownloadWithProgress(
    context: Context,
    url: String,
    version: String,
    onProgress: (Float, Long, Long) -> Unit,
    onComplete: (File) -> Unit,
    onError: (String) -> Unit
) {
    try {
        val file = File(context.getExternalFilesDir(null), "MioLockKill-$version.apk")
        if (file.exists()) file.delete()

        val request = DownloadManager.Request(Uri.parse(url)).apply {
            setTitle("MioLockKill $version")
            setDescription("正在下载新版本...")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            setDestinationInExternalFilesDir(context, null, "MioLockKill-$version.apk")
            setMimeType("application/vnd.android.package-archive")
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
        }

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = dm.enqueue(request)

        val handler = android.os.Handler(context.mainLooper)
        val query = DownloadManager.Query().setFilterById(downloadId)

        val runnable = object : Runnable {
            override fun run() {
                val cursor = dm.query(query)
                if (cursor.moveToFirst()) {
                    val status = cursor.getInt(
                        cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                    )
                    val downloaded = cursor.getLong(
                        cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    )
                    val total = cursor.getLong(
                        cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    )
                    val p = if (total > 0) downloaded.toFloat() / total.toFloat() else 0f
                    onProgress(p, downloaded, total)

                    when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            cursor.close()
                            if (file.exists() && file.length() > 0) {
                                onComplete(file)
                            } else {
                                onError("文件无效")
                            }
                            return
                        }
                        DownloadManager.STATUS_FAILED -> {
                            val reason = cursor.getInt(
                                cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)
                            )
                            cursor.close()
                            onError("下载失败 (reason=$reason)")
                            return
                        }
                    }
                }
                cursor.close()
                handler.postDelayed(this, 500L)
            }
        }
        handler.post(runnable)

    } catch (e: Exception) {
        onError(e.message ?: "未知错误")
    }
}

private fun installApk(context: Context, file: File) {
    try {
        val uri = MyFileProvider.getUriForFile(context, file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        MioToasterHolder.error("安装失败：${e.message}")
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1 -> String.format("%.1f MB", mb)
        kb >= 1 -> String.format("%.0f KB", kb)
        else -> "$bytes B"
    }
}

private fun openBrowser(context: Context, url: String) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: Exception) {
        MioToasterHolder.error("无法打开浏览器")
    }
}
