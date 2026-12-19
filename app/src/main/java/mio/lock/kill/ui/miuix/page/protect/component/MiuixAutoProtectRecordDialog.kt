package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.protect.AutoProtectRecord
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MiuixAutoProtectRecordDialog(
    records: List<AutoProtectRecord>,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme

    WindowDialog(
        show = true,
        title = "拦截记录",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (records.isNotEmpty()) {
                TextButton(
                    text = "清除全部",
                    onClick = onClear,
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                )
            }

            if (records.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "暂无拦截记录",
                        fontSize = 14.sp,
                        color = colorScheme.onSurfaceVariantSummary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(records, key = { "${it.timestamp}_${it.packageName}" }) { record ->
                        MiuixRecordItem(record)
                    }
                }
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

@Composable
private fun MiuixRecordItem(record: AutoProtectRecord) {
    val colorScheme = MiuixTheme.colorScheme

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    record.appName.ifBlank { record.packageName },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (record.success) "成功" else "失败",
                    fontSize = 11.sp,
                    color = if (record.success) colorScheme.primary else colorScheme.error
                )
            }
            Text(
                record.packageName,
                fontSize = 11.sp,
                color = colorScheme.onSurfaceVariantSummary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "原因：${record.reason}",
                fontSize = 12.sp,
                color = colorScheme.onSurfaceVariantSummary
            )
            if (record.actionLabels.isNotBlank()) {
                Text(
                    "动作：${record.actionLabels}",
                    fontSize = 11.sp,
                    color = colorScheme.primary
                )
            }
            Text(
                formatTime(record.timestamp),
                fontSize = 10.sp,
                color = colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

private fun formatTime(ts: Long): String {
    if (ts <= 0) return ""
    val sdf = SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault())
    return sdf.format(Date(ts))
}
