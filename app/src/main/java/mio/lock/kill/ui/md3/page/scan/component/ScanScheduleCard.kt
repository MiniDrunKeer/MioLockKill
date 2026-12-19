package mio.lock.kill.ui.md3.page.scan.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mio.lock.kill.core.virus.ScanScheduleConfig

/**
 * 定时轮查卡片。
 *
 * 开关 + 间隔调节，开启后按固定间隔扫一遍已安装应用。
 */
@Composable
fun ScanScheduleCard(
    enabled: Boolean,
    intervalMinutes: Int,
    lastScanAt: Long,
    onToggle: (Boolean) -> Unit,
    onIntervalChange: (Int) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "定时轮查",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (enabled) {
                            "每 " + intervalMinutes + " 分钟自动检查一次"
                        } else {
                            "开启后按固定间隔自动检查已装应用"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = enabled, onCheckedChange = onToggle)
            }

            if (enabled) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "间隔",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = formatInterval(intervalMinutes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(15, 30, 60, 180, 360).forEach { m ->
                        FilterChip(
                            selected = intervalMinutes == m,
                            onClick = { onIntervalChange(m) },
                            label = { Text(formatInterval(m)) }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Slider(
                    value = intervalMinutes.toFloat(),
                    onValueChange = { onIntervalChange(it.toInt().coerceIn(5, 1440)) },
                    valueRange = 5f..1440f,
                    modifier = Modifier.fillMaxWidth()
                )
                if (lastScanAt > 0) {
                    val sdf = java.text.SimpleDateFormat(
                        "MM-dd HH:mm", java.util.Locale.getDefault()
                    )
                    Text(
                        text = "上次轮查：" + sdf.format(java.util.Date(lastScanAt)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun formatInterval(minutes: Int): String = when {
    minutes >= 60 && minutes % 60 == 0 -> (minutes / 60).toString() + " 小时"
    else -> minutes.toString() + " 分钟"
}
