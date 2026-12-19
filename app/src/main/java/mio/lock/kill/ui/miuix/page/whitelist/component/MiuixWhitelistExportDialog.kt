package mio.lock.kill.ui.miuix.page.whitelist.component
import mio.lock.kill.ui.common.toast.MioToasterHolder

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixWhitelistExportDialog(
    exportText: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    WindowDialog(
        show = true,
        title = "导出白名单",
        summary = exportText,
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("whitelist", exportText))
                    MioToasterHolder.success("已复制到剪贴板")
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp
            ) { Text("复制") }

            TextButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp
            )
        }
    }
}
