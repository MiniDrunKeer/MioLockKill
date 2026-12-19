package mio.lock.kill.ui.md3.page.update.component
import mio.lock.kill.ui.common.toast.MioToasterHolder

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mio.lock.kill.MyFileProvider
import mio.lock.kill.ui.common.data.UpdateInfo
import java.io.File

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpdateDialog(
    info: UpdateInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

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

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text("发现新版本 ${info.version}", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("更新内容：", style = MaterialTheme.typography.labelMedium)
                Text(
                    info.updateLog.ifBlank { "暂无更新说明" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (downloading) {
                    Spacer(Modifier.height(8.dp))
                    LinearWavyProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        amplitude = { 1f },
                        wavelength = 40.dp,
                        waveSpeed = 40.dp
                    )
                    Text(
                        "${(progress * 100).toInt()}%  (${formatSize(downloadedBytes)} / ${formatSize(totalBytes)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            val file = downloadedFile
            if (file != null && file.exists()) {
                Button(
                    shape = RoundedCornerShape(12.dp),
                    onClick = { installApk(context, file) }
                ) { Text("立即安装") }
            } else {
                Button(
                    shape = RoundedCornerShape(12.dp),
                    enabled = !downloading,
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
                    }
                ) { Text(if (downloading) "下载中..." else "直接下载") }
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    enabled = !downloading,
                    onClick = onDismiss
                ) { Text("稍后") }
            }
        }
    )
}

// ==================== 下载逻辑 ====================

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
