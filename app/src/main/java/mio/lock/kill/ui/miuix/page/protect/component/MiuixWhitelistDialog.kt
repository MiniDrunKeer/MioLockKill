package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.whitelist.WhitelistAppData
import mio.lock.kill.ui.miuix.page.whitelist.component.MiuixWhitelistItem
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixWhitelistDialog(
    apps: List<WhitelistAppData>,
    iconCache: Map<String, ImageBitmap>,
    onRemoveBatch: (List<String>) -> Unit,
    onRemoveSingle: (String) -> Unit,
    onAddApps: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onDismiss: () -> Unit
) {
    WindowDialog(
        show = true,
        title = "白名单管理",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (apps.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(160.dp)) {
                    Text(
                        "暂无白名单应用",
                        fontSize = 14.sp,
                        color = colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.align(androidx.compose.ui.Alignment.Center)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        MiuixWhitelistItem(
                            app = app,
                            icon = iconCache[app.packageName],
                            onRemove = { onRemoveSingle(app.packageName) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onAddApps,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp
            ) {
                Text("添加应用至白名单")
            }
            TextButton(
                text = "关闭",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp
            )
        }
    }
}