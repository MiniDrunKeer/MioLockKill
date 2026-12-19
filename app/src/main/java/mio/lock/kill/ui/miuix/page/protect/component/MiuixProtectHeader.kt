package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.theme.isInDarkTheme
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.isDynamicColor
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
fun MiuixProtectHeader(
    isProtectionActive: Boolean,
    protectMode: String,
    authMode: String,
    whitelistCount: Int,
    isFullProtection: Boolean,
    onToggleProtection: () -> Unit,
    onSelectRange: () -> Unit,
    onOpenWhitelist: () -> Unit
) {
    val isDark = isInDarkTheme()
    
    // 主卡背景色
    val cardColor = if (isProtectionActive) {
        if (isDynamicColor) colorScheme.primaryContainer else (if (isDark) androidx.compose.ui.graphics.Color(0xFF1A3825) else androidx.compose.ui.graphics.Color(0xFFDFFAE4))
    } else {
        colorScheme.surfaceContainerHighest
    }
    
    val onCardColor = if (isProtectionActive) colorScheme.onPrimaryContainer else colorScheme.onSurface.copy(alpha = 0.8f)
    val iconTint = if (isProtectionActive) colorScheme.primary else colorScheme.error

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 大标题
        Text(
            text = "MioLockKill",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
        )

        // 2. 左右双卡片布局
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 左侧主卡片
            Card(
                modifier = Modifier.weight(1.3f).fillMaxHeight().clickable { onToggleProtection() },
                colors = CardDefaults.defaultColors(color = cardColor),
                pressFeedbackType = PressFeedbackType.Tilt,
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(0.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = if (isProtectionActive) Icons.Rounded.CheckCircleOutline else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = iconTint.copy(alpha = 0.2f),
                        modifier = Modifier.size(110.dp).align(Alignment.BottomEnd).offset(x = 12.dp, y = 12.dp)
                    )
                    Column(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = if (isProtectionActive) "防护中" else "点击激活", // ★ 修改了这里
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = onCardColor
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = authMode,
                                fontSize = 14.sp,
                                color = onCardColor.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }

            // 右侧两个小卡片
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 防护范围
                Card(
                    modifier = Modifier.weight(1f).fillMaxWidth().clickable { onSelectRange() },
                    colors = CardDefaults.defaultColors(color = colorScheme.surfaceContainerHighest),
                    pressFeedbackType = PressFeedbackType.Tilt,
                    cornerRadius = 20.dp,
                    insideMargin = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxSize()) {
                        Text("防护范围", fontSize = 13.sp, color = colorScheme.onSurface.copy(alpha = 0.6f))
                        Spacer(Modifier.height(4.dp))
                        Text(protectMode, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colorScheme.onSurface)
                    }
                }
                // 白名单
                Card(
                    modifier = Modifier.weight(1f).fillMaxWidth().clickable { onOpenWhitelist() },
                    colors = CardDefaults.defaultColors(color = colorScheme.surfaceContainerHighest),
                    pressFeedbackType = PressFeedbackType.Tilt,
                    cornerRadius = 20.dp,
                    insideMargin = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxSize()) {
                        Text("白名单", fontSize = 13.sp, color = colorScheme.onSurface.copy(alpha = 0.6f))
                        Spacer(Modifier.height(4.dp))
                        Text("$whitelistCount", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colorScheme.onSurface)
                    }
                }
            }
        }

    }
}

// ================= 自动模式的启动/历史双卡片 =================
@Composable
fun MiuixAutoProtectControlRow(
    isActive: Boolean,
    todayBlockCount: Int,
    onToggle: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 左侧启动
        Card(
            modifier = Modifier.weight(1.3f).height(110.dp).clickable { onToggle() },
            colors = CardDefaults.defaultColors(color = if (isActive) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest),
            pressFeedbackType = PressFeedbackType.Tilt,
            cornerRadius = 24.dp,
            insideMargin = PaddingValues(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isActive) Icons.Rounded.Close else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = if (isActive) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isActive) "停止防护" else "自动防护未开启",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isActive) colorScheme.onPrimaryContainer else colorScheme.onSurface
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (isActive) "正在后台监控" else "点击激活", // ★ 这里也改了
                    fontSize = 13.sp,
                    color = if (isActive) colorScheme.onPrimaryContainer.copy(alpha = 0.7f) else colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }

        // 右侧历史
        Card(
            modifier = Modifier.weight(1f).height(110.dp).clickable { onOpenHistory() },
            colors = CardDefaults.defaultColors(color = colorScheme.surfaceContainerHighest),
            pressFeedbackType = PressFeedbackType.Tilt,
            cornerRadius = 24.dp,
            insideMargin = PaddingValues(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "查看历史",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface
                )
                Text(
                    text = "今日拦截 $todayBlockCount",
                    fontSize = 12.sp,
                    color = colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}