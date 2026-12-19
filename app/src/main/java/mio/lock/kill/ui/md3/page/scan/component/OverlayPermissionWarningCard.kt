package mio.lock.kill.ui.md3.page.scan.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun OverlayPermissionWarningCard(
    accessibilityEnabled: Boolean,
    overlayGranted: Boolean,
    notificationKeepAlive: Boolean,
    floatingKeepAlive: Boolean,
    batteryOptIgnored: Boolean,
    onAutoEnableAccessibility: () -> Unit,
    onManualEnableAccessibility: () -> Unit,
    onGrantOverlay: () -> Unit,
    onOpenSettings: () -> Unit,
    onGrantBatteryOpt: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "arrow_rotation"
    )

    val missingCount = listOf(
        accessibilityEnabled,
        overlayGranted,
        notificationKeepAlive,
        floatingKeepAlive,
        batteryOptIgnored
    ).count { !it }

    // ★ 使用 tertiaryContainer 替代高饱和的 errorContainer，降低视觉刺激
    val containerColor = MaterialTheme.colorScheme.tertiaryContainer
    val contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    val iconColor = MaterialTheme.colorScheme.tertiary

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 顶部摘要栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Warning, null,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "检测到 $missingCount 项权限未开启",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    Text(
                        text = if (expanded) "点击收起" else "开启实时扫描需要以下配置，点击展开",
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.8f)
                    )
                }
                Icon(
                    Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = contentColor,
                    modifier = Modifier.rotate(rotation)
                )
            }

            // 展开的详细列表与操作按钮
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(
                        color = contentColor.copy(alpha = 0.15f),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )

                    // 检查项列表
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CheckItem("无障碍服务（推荐，弹红框）", accessibilityEnabled, contentColor)
                        CheckItem("悬浮窗权限（兜底）", overlayGranted, contentColor)
                        CheckItem("通知栏保活", notificationKeepAlive, contentColor)
                        CheckItem("悬浮窗保活", floatingKeepAlive, contentColor)
                        CheckItem("关闭电池优化", batteryOptIgnored, contentColor)
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    if (!accessibilityEnabled) {
                        Button(
                            onClick = onAutoEnableAccessibility,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            )
                        ) {
                            Text("用 Shizuku 自动开启无障碍", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onManualEnableAccessibility,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = contentColor
                            )
                        ) {
                            Text("手动去无障碍设置开启", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!overlayGranted) {
                        Button(
                            onClick = onGrantOverlay,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            )
                        ) {
                            Text("授权悬浮窗权限", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!notificationKeepAlive || !floatingKeepAlive) {
                        Button(
                            onClick = onOpenSettings,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            )
                        ) {
                            Text("去开启保活功能", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (notificationKeepAlive && floatingKeepAlive && !batteryOptIgnored) {
                        Button(
                            onClick = onGrantBatteryOpt,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            )
                        ) {
                            Text("去关闭电池优化", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckItem(label: String, granted: Boolean, contentColor: Color) {
    val color = if (granted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp)
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = contentColor
        )
    }
}