package mio.lock.kill.ui.miuix.page.whitelist.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixWhitelistImportDialog(
    onImport: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var importText by remember { mutableStateOf("") }

    WindowDialog(
        show = true,
        title = "导入白名单",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextField(
                value = importText,
                onValueChange = { importText = it },
                modifier = Modifier.fillMaxWidth(),
                label = "每行一个包名",
                useLabelAsPlaceholder = true,
                minLines = 4
            )

            Button(
                onClick = {
                    val pkgs = importText.split("\n", ",").map { it.trim() }.filter { it.isNotEmpty() }
                    onImport(pkgs)
                },
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp
            ) { Text("导入") }

            TextButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp
            )
        }
    }
}