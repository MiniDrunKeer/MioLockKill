package mio.lock.kill.ui.md3.page.protect.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.clickable
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.motion.MioMotion
import mio.lock.kill.ui.common.motion.pressScale
import mio.lock.kill.ui.common.motion.rememberBreathingAlpha

/**
 * 防护页顶部状态区。
 *
 * 视觉规则：
 *  - 不使用装饰性大图标水印
 *  - 不用渐变色
 *  - 状态用"实心盾牌 + 呼吸圆点"表达，克制
 */
@Composable
fun MioProtectHeader(
    isProtectionActive: Boolean,
    protectMode: String,
    authMode: String,
    whitelistCount: Int,
    isFullProtection: Boolean,
    onToggleProtection: () -> Unit,
    onSelectRange: () -> Unit,
    onOpenWhitelist: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ---------- 主状态卡 ----------
        ProtectStatusCard(
            isActive = isProtectionActive,
            protectMode = protectMode,
            authMode = authMode,
            onToggle = onToggleProtection
        )

        // ---------- 快捷入口 ----------
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickEntry(
                modifier = Modifier.weight(1f),
                title = "防护范围",
                value = if (isFullProtection) "全面" else "自定义",
                icon = Icons.Outlined.Tune,
                onClick = onSelectRange
            )
            QuickEntry(
                modifier = Modifier.weight(1f),
                title = "白名单",
                value = "$whitelistCount 项",
                icon = Icons.Outlined.Block,
                onClick = onOpenWhitelist
            )
        }
    }
}

/**
 * 主状态卡。
 */
@Composable
private fun ProtectStatusCard(
    isActive: Boolean,
    protectMode: String,
    authMode: String,
    onToggle: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }

    val container by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = MioMotion.standard(),
        label = "statusContainer"
    )

    val content by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = MioMotion.standard(),
        label = "statusContent"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onToggle)
            .pressScale(interaction, 0.98f),
        shape = RoundedCornerShape(28.dp),
        color = container
    ) {
        Column(Modifier.padding(22.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 盾牌图标：激活时实心，未激活时描边
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(content.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isActive) Icons.Rounded.Shield else Icons.Outlined.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = content
                    )
                }

                Spacer(Modifier.width(16.dp))

                Column(Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = isActive,
                        transitionSpec = {
                            fadeIn(MioMotion.fast()) togetherWith fadeOut(MioMotion.fast())
                        },
                        label = "statusTitle"
                    ) { active ->
                        Text(
                            text = if (active) "防护运行中" else "防护未开启",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = content
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isActive) {
                            val dotAlpha = rememberBreathingAlpha(enabled = true)
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = dotAlpha.value))
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = "$protectMode · $authMode",
                            fontSize = 13.sp,
                            color = content.copy(alpha = 0.72f)
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = content.copy(alpha = 0.5f)
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = if (isActive) "点击暂停防护" else "点击开启防护",
                fontSize = 12.sp,
                color = content.copy(alpha = 0.6f)
            )
        }
    }
}

/**
 * 快捷入口方块。
 */
@Composable
private fun QuickEntry(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .pressScale(interaction),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = title,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun AutoProtectControlRow(
    isActive: Boolean,
    isStarting: Boolean,
    keepAliveEnabled: Boolean,
    todayBlockCount: Int,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 左侧：启动/停止防护 + 长按保活
        Card(
            modifier = Modifier
                .weight(1.3f) // 左边稍微宽一点点
                .height(110.dp)
                .combinedClickable(
                    enabled = !isStarting,
                    onClick = onToggle,
                    onLongClick = onLongPress
                ),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = when {
                    keepAliveEnabled -> MaterialTheme.colorScheme.errorContainer
                    isActive -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when {
                            keepAliveEnabled -> Icons.Filled.Whatshot
                            isActive -> Icons.Filled.Close
                            else -> Icons.Filled.PlayArrow
                        },
                        contentDescription = null,
                        tint = when {
                            keepAliveEnabled -> MaterialTheme.colorScheme.onErrorContainer
                            isActive -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            keepAliveEnabled -> "极强保活中"
                            isActive -> "停止防护"
                            else -> "自动防护未开启"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            keepAliveEnabled -> MaterialTheme.colorScheme.onErrorContainer
                            isActive -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = when {
                        keepAliveEnabled -> "长按关闭保活"
                        isActive -> "长按开启极强保活"
                        else -> "点击启动 · 长按开保活"
                    },
                    fontSize = 13.sp,
                    color = when {
                        keepAliveEnabled -> MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                        isActive -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }

        // 右侧：查看历史（不变）
        Card(
            modifier = Modifier
                .weight(1f)
                .height(110.dp)
                .clickable { onOpenHistory() },
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "查看历史",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "今日拦截 $todayBlockCount",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
