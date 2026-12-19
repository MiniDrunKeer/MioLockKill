package mio.lock.kill.ui.md3.page.scan.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mio.lock.kill.core.scan.ScanConfig

/**
 * 扫描行为配置卡片（可折叠）。
 */
@Composable
fun ScanConfigCard(
    suspectPopupEnabled: Boolean,
    suspectAction: String,
    suspectDelay: Int,
    confirmedAction: String,
    confirmedDelay: Int,
    onSuspectPopupChange: (Boolean) -> Unit,
    onSuspectActionChange: (String) -> Unit,
    onSuspectDelayChange: (Int) -> Unit,
    onConfirmedActionChange: (String) -> Unit,
    onConfirmedDelayChange: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // ===== 标题栏（可点击折叠）=====
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "扫描行为配置",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        buildSummary(suspectPopupEnabled, suspectAction, suspectDelay, confirmedAction, confirmedDelay),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "折叠" else "展开",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            // ===== 展开内容 =====
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // ===== 疑似病毒 =====
                    Text(
                        "疑似病毒",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "弹出警告",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "疑似病毒是否弹出警告框",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = suspectPopupEnabled,
                            onCheckedChange = onSuspectPopupChange
                        )
                    }

                    Text(
                        "事件",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = suspectAction == ScanConfig.ACTION_NONE,
                            onClick = { onSuspectActionChange(ScanConfig.ACTION_NONE) },
                            label = { Text("不处理") }
                        )
                        FilterChip(
                            selected = suspectAction == ScanConfig.ACTION_FORCE_UNINSTALL,
                            onClick = { onSuspectActionChange(ScanConfig.ACTION_FORCE_UNINSTALL) },
                            label = { Text("强力卸载") }
                        )
                    }

                    DelaySlider(
                        label = "执行延迟",
                        value = suspectDelay,
                        enabled = suspectAction == ScanConfig.ACTION_FORCE_UNINSTALL,
                        onValueChange = onSuspectDelayChange
                    )

                    Spacer(Modifier.height(4.dp))

                    // ===== 确认病毒 =====
                    Text(
                        "确认病毒",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = confirmedAction == ScanConfig.ACTION_NONE,
                            onClick = { onConfirmedActionChange(ScanConfig.ACTION_NONE) },
                            label = { Text("不处理") }
                        )
                        FilterChip(
                            selected = confirmedAction == ScanConfig.ACTION_FORCE_UNINSTALL,
                            onClick = { onConfirmedActionChange(ScanConfig.ACTION_FORCE_UNINSTALL) },
                            label = { Text("强力卸载") }
                        )
                    }

                    DelaySlider(
                        label = "执行延迟",
                        value = confirmedDelay,
                        enabled = confirmedAction == ScanConfig.ACTION_FORCE_UNINSTALL,
                        onValueChange = onConfirmedDelayChange
                    )
                }
            }
        }
    }
}

/**
 * 折叠状态下的摘要文案。
 */
private fun buildSummary(
    suspectPopupEnabled: Boolean,
    suspectAction: String,
    suspectDelay: Int,
    confirmedAction: String,
    confirmedDelay: Int
): String {
    fun actionText(action: String, delay: Int): String {
        return if (action == ScanConfig.ACTION_FORCE_UNINSTALL) {
            if (delay == 0) "强力卸载" else "强力卸载（${delay}s）"
        } else {
            "不处理"
        }
    }
    val suspect = if (suspectPopupEnabled) actionText(suspectAction, suspectDelay) else "不弹窗"
    val confirmed = actionText(confirmedAction, confirmedDelay)
    return "疑似：$suspect · 确认：$confirmed"
}

@Composable
private fun DelaySlider(
    label: String,
    value: Int,
    enabled: Boolean,
    onValueChange: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                if (value == 0) "None" else "${value}s",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = if (enabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toInt()) },
            valueRange = 0f..10f,
            steps = 9,
            enabled = enabled
        )
    }
}