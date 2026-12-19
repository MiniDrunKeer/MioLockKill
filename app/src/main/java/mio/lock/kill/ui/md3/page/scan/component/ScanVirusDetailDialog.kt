package mio.lock.kill.ui.md3.page.scan.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mio.lock.kill.ui.common.viewmodel.scan.ScanResult

/**
 * 病毒详情弹窗。
 *
 * 确定病毒：显示病毒名 + 介绍
 * 疑似：显示分数 + 命中项
 */
@Composable
fun ScanVirusDetailDialog(
    result: ScanResult,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (result.isConfirmedVirus) "确定病毒" else "${result.suspicionPercent}% 疑似",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = result.appName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = result.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(4.dp))

                if (result.isConfirmedVirus && result.matchedViruses.isNotEmpty()) {
                    Text(
                        text = "命中的病毒：",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    result.matchedViruses.forEach { v ->
                        Column {
                            Text(
                                text = "• ${v.virusName}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (v.description.isNotEmpty()) {
                                Text(
                                    text = v.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "命中项：",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (result.matchedSignCount > 0) {
                        Text("• 病毒签名 ${result.matchedSignCount} 条")
                    }
                    if (result.matchedKeywordCount > 0) {
                        Text("• 关键词 ${result.matchedKeywordCount} 条")
                    }
                    if (result.matchedPackageCount > 0) {
                        Text("• 包名列表 ${result.matchedPackageCount} 条")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
        shape = MaterialTheme.shapes.extraLarge
    )
}