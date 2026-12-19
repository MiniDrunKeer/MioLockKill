package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixModeSelectorDialog(
    currentMode: Int,
    onModeSelected: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    WindowDialog(
        show = true,
        title = "选择防护模式",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ModeRow("普通模式", "仅拦截指定应用", currentMode == 0) { onModeSelected(0) }
            ModeRow("全面模式", "拦截所有非白名单应用", currentMode == 1) { onModeSelected(1) }
            ModeRow("自动模式", "智能检测并处理风险", currentMode == 2) { onModeSelected(2) }

            Spacer(Modifier.height(12.dp))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), minWidth = 0.dp) {
                Text("取消")
            }
        }
    }
}

@Composable
private fun ModeRow(
    title: String,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            state = if (selected) ToggleableState.On else ToggleableState.Off,
            onClick = onClick
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, fontSize = 15.sp, color = colorScheme.onSurface)
            Text(desc, fontSize = 12.sp, color = colorScheme.onSurface.copy(alpha = 0.6f))
        }
    }
}
