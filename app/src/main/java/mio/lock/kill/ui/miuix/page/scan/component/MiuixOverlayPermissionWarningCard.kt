package mio.lock.kill.ui.miuix.page.scan.component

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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixOverlayPermissionWarningCard(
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
    val colorScheme = MiuixTheme.colorScheme

    // ★ Miuix 没有 tertiary，用 errorContainer 降透明度，让红色不那么刺眼
    val containerColor = colorScheme.errorContainer.copy(alpha = 0.55f)
    val contentColor = colorScheme.onSurface
    val iconColor = colorScheme.error

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        colors = CardDefaults.defaultColors(
            color = containerColor,
            contentColor = contentColor
        ),
        insideMargin = PaddingValues(16.dp)
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Filled.Warning, null,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    "开启实时扫描需要以下配置",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
            }
            Spacer(Modifier.height(10.dp))

            MiuixCheckItem("无障碍服务（推荐，弹红框）", accessibilityEnabled, contentColor)
            MiuixCheckItem("悬浮窗权限（兜底）", overlayGranted, contentColor)
            MiuixCheckItem("通知栏保活", notificationKeepAlive, contentColor)
            MiuixCheckItem("悬浮窗保活", floatingKeepAlive, contentColor)
            MiuixCheckItem("关闭电池优化", batteryOptIgnored, contentColor)

            Spacer(Modifier.height(12.dp))

            if (!accessibilityEnabled) {
                Button(
                    onClick = onAutoEnableAccessibility,
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp,
                    colors = ButtonDefaults.buttonColors(
                        color = colorScheme.error,
                        contentColor = colorScheme.onError
                    )
                ) {
                    Text("用 Shizuku 自动开启无障碍", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onManualEnableAccessibility,
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp,
                    colors = ButtonDefaults.buttonColors(
                        color = colorScheme.surfaceContainerHighest,
                        contentColor = colorScheme.onSurface
                    )
                ) {
                    Text("手动去无障碍设置开启", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
            }

            if (!overlayGranted) {
                Button(
                    onClick = onGrantOverlay,
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp,
                    colors = ButtonDefaults.buttonColors(
                        color = colorScheme.error,
                        contentColor = colorScheme.onError
                    )
                ) {
                    Text("授权悬浮窗权限", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
            }

            if (!notificationKeepAlive || !floatingKeepAlive) {
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp,
                    colors = ButtonDefaults.buttonColors(
                        color = colorScheme.error,
                        contentColor = colorScheme.onError
                    )
                ) {
                    Text("去开启保活功能", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
            }

            if (notificationKeepAlive && floatingKeepAlive && !batteryOptIgnored) {
                Button(
                    onClick = onGrantBatteryOpt,
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp,
                    colors = ButtonDefaults.buttonColors(
                        color = colorScheme.error,
                        contentColor = colorScheme.onError
                    )
                ) {
                    Text("去关闭电池优化", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MiuixCheckItem(label: String, granted: Boolean, contentColor: Color) {
    val color = if (granted) MiuixTheme.colorScheme.primary
                else MiuixTheme.colorScheme.error
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 3.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp)
        )
        Text(
            label,
            fontSize = 14.sp,
            color = contentColor
        )
    }
}