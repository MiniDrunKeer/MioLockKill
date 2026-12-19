package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.layout.*

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MiuixAutoProtectStatusCard(
    isActive: Boolean,
    isStarting: Boolean,
    detectedToday: Int,
    blockedToday: Int,
    keepAliveEnabled: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    onClick: () -> Unit = {}
) {
    val colorScheme = MiuixTheme.colorScheme

    val containerColor = if (isActive) {
        colorScheme.secondaryContainer
    } else {
        colorScheme.surfaceContainer
    }
    val contentColor = if (isActive) {
        colorScheme.onSecondaryContainer
    } else {
        colorScheme.onSurface
    }
    val watermarkColor = if (isActive) {
        colorScheme.primary.copy(alpha = 0.8f)
    } else {
        colorScheme.onSurface.copy(alpha = 0.15f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        colors = CardDefaults.defaultColors(color = containerColor),
        insideMargin = PaddingValues(20.dp),
        cornerRadius = 24.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongPress
                )
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 60.dp, y = 40.dp),
                contentAlignment = Alignment.BottomEnd
            ) {
                Icon(
                    imageVector = if (isActive) Icons.Filled.VerifiedUser else Icons.Filled.Shield,
                    contentDescription = null,
                    tint = watermarkColor,
                    modifier = Modifier.size(170.dp)
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isActive) Icons.Filled.CheckCircle else Icons.Filled.PauseCircle,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isActive) "自动防护运行中" else "自动防护未开启",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor
                    )

                    if (keepAliveEnabled) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colorScheme.error)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Whatshot,
                                    null,
                                    tint = colorScheme.onError,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "极强保活",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onError
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                Text(
                    text = when {
                        keepAliveEnabled -> "极强 保活运行中，自动修复无障碍/悬浮窗/进程"
                        isActive -> "正在后台检测 音量 / 壁纸 / 悬浮窗"
                        else -> "开启后自动检测并 处理可疑应用"
                    },
                    fontSize = 13.sp,
                    color = contentColor.copy(alpha = 0.75f)
                )

                Spacer(Modifier.height(20.dp))

                if (isActive) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        MiuixStatItem(detectedToday.toString(), "今日检测", contentColor)
                        MiuixStatItem(blockedToday.toString(), "已拦截", contentColor)
                    }
                    Spacer(Modifier.height(20.dp))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            when {
                                isStarting -> colorScheme.primary.copy(alpha = 0.6f)
                                isActive -> colorScheme.error
                                else -> colorScheme.primary
                            }
                        )
                        .combinedClickable(
                            enabled = !isStarting,
                            onClick = onToggle,
                            onLongClick = onLongPress
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isStarting) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "启动中…",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onPrimary
                            )
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (isActive) Icons.Filled.PowerSettingsNew else Icons.Filled.PlayArrow,
                                null,
                                tint = if (isActive) colorScheme.onError else colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                when {
                                    keepAliveEnabled -> "极强保活中（长按关闭）"
                                    isActive -> " 关闭自动防护（长按开保活）"
                                    else -> "开启 自动防护"
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isActive) colorScheme.onError else colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixStatItem(value: String, label: String, color: Color) {
    Column {
        Text(
            value,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            label,
            fontSize = 12.sp,
            color = color.copy(alpha = 0.7f)
        )
    }
}