package mio.lock.kill.ui.md3.page.log
import mio.lock.kill.ui.common.toast.MioToasterHolder

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import mio.lock.kill.MyFileProvider
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.common.viewmodel.log.LogEntry
import java.io.File

internal fun copyEntries(context: Context, entries: List<LogEntry>) {
    if (entries.isEmpty()) {
        MioToasterHolder.show("没有可复制的内容")
        return
    }
    val text = entries.joinToString("\n") { it.toLine() }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("logs", text))
    MioToasterHolder.success("已复制 ${entries.size} 条日志")
}

internal fun copyAll(context: Context) {
    val text = AppLogger.exportText()
    if (text.isBlank()) {
        MioToasterHolder.show("暂无日志")
        return
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("logs", text))
    MioToasterHolder.success("已复制全部日志")
}

internal fun shareAll(context: Context) {
    val text = AppLogger.exportText()
    if (text.isBlank()) {
        MioToasterHolder.show("暂无日志")
        return
    }
    try {
        val logDir = File(context.cacheDir, "logs").apply { mkdirs() }
        val fileName = "lock-killer-log-${System.currentTimeMillis()}.txt"
        val logFile = File(logDir, fileName)
        logFile.writeText(text)

        // 用自写 MyFileProvider（与 ApkToolViewModel 一致）
        val uri = MyFileProvider.getUriForFile(context, logFile)

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "澪御日志")
            putExtra(Intent.EXTRA_TEXT, "共 ${AppLogger.logs.value.size} 条日志")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享日志"))
    } catch (e: Exception) {
        MioToasterHolder.error("分享失败: ${e.message}")
    }
}

internal fun toggleSelection(selectedIds: MutableList<Long>, id: Long) {
    if (id in selectedIds) selectedIds.remove(id) else selectedIds.add(id)
}
