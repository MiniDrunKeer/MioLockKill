package mio.lock.kill.ui.miuix.page.scan.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixScanRealtimeSwitchCard(
    realtimeOn: Boolean,
    autoUpdateOn: Boolean,
    overlayGranted: Boolean,
    onRealtimeChange: (Boolean) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column {
            MiuixSwitchRow(
                title = "实时扫描",
                subtitle = if (overlayGranted) "安装/卸载应用时自动扫描"
                           else "需要悬浮窗权限才能开启",
                checked = realtimeOn,
                enabled = overlayGranted,
                onCheckedChange = onRealtimeChange
            )
            MiuixSwitchRow(
                title = "自动更新病毒库",
                subtitle = "进入 App 时自动检查更新",
                checked = autoUpdateOn,
                enabled = true,
                onCheckedChange = onAutoUpdateChange
            )
        }
    }
}

@Composable
private fun MiuixSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) colorScheme.onSurface
                        else colorScheme.onSurface.copy(alpha = 0.4f)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}
