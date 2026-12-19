package mio.lock.kill.ui.miuix.page.scan.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.core.scan.ScanConfig
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Miuix 扫描行为配置卡片（可折叠）。
 */
@Composable
fun MiuixScanConfigCard(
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
    val colorScheme = MiuixTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(0.dp)
    ) {
        Column {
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
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary
                    )
                    Text(
                        buildSummary(
                            suspectPopupEnabled, suspectAction, suspectDelay,
                            confirmedAction, confirmedDelay
                        ),
                        fontSize = 12.sp,
                        color = colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "折叠" else "展开",
                    tint = colorScheme.onSurface.copy(alpha = 0.6f),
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
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                ) {
                    // ===== 疑似病毒 =====
                    Text(
                        "疑似病毒",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "弹出警告",
                                fontSize = 14.sp,
                                color = colorScheme.onSurface
                            )
                            Text(
                                "疑似病毒是否弹出警告框",
                                fontSize = 12.sp,
                                color = colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                        Switch(
                            checked = suspectPopupEnabled,
                            onCheckedChange = onSuspectPopupChange
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    MiuixActionChips(
                        label = "事件",
                        current = suspectAction,
                        onChange = onSuspectActionChange
                    )
                    Spacer(Modifier.height(8.dp))
                    MiuixDelaySlider(
                        label = "执行延迟",
                        value = suspectDelay,
                        enabled = suspectAction == ScanConfig.ACTION_FORCE_UNINSTALL,
                        onValueChange = onSuspectDelayChange
                    )

                    Spacer(Modifier.height(16.dp))

                    // ===== 确认病毒 =====
                    Text(
                        "确认病毒",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    MiuixActionChips(
                        label = "事件",
                        current = confirmedAction,
                        onChange = onConfirmedActionChange
                    )
                    Spacer(Modifier.height(8.dp))
                    MiuixDelaySlider(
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
        } else "不处理"
    }
    val suspect = if (suspectPopupEnabled) actionText(suspectAction, suspectDelay) else "不弹窗"
    val confirmed = actionText(confirmedAction, confirmedDelay)
    return "疑似：$suspect · 确认：$confirmed"
}

@Composable
private fun MiuixActionChips(
    label: String,
    current: String,
    onChange: (String) -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
    Column {
        Text(
            label,
            fontSize = 12.sp,
            color = colorScheme.onSurface.copy(alpha = 0.5f)
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onChange(ScanConfig.ACTION_NONE) },
                minWidth = 0.dp,
                colors = ButtonDefaults.buttonColors(
                    color = if (current == ScanConfig.ACTION_NONE) colorScheme.primary
                            else colorScheme.secondaryContainer,
                    contentColor = if (current == ScanConfig.ACTION_NONE) colorScheme.onPrimary
                                   else colorScheme.onSurface
                )
            ) { Text("不处理") }
            Button(
                onClick = { onChange(ScanConfig.ACTION_FORCE_UNINSTALL) },
                minWidth = 0.dp,
                colors = ButtonDefaults.buttonColors(
                    color = if (current == ScanConfig.ACTION_FORCE_UNINSTALL) colorScheme.primary
                            else colorScheme.secondaryContainer,
                    contentColor = if (current == ScanConfig.ACTION_FORCE_UNINSTALL) colorScheme.onPrimary
                                   else colorScheme.onSurface
                )
            ) { Text("强力卸载") }
        }
    }
}

@Composable
private fun MiuixDelaySlider(
    label: String,
    value: Int,
    enabled: Boolean,
    onValueChange: (Int) -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                label,
                fontSize = 12.sp,
                color = colorScheme.onSurface.copy(alpha = 0.5f)
            )
            Text(
                if (value == 0) "None" else "${value}s",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) colorScheme.primary
                        else colorScheme.onSurface.copy(alpha = 0.4f)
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