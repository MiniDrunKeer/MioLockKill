package mio.lock.kill.ui.md3.page.protect.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 防护主卡片 —— 页面唯一的主角，参照 SukiSU-Nova 的 ActiveStatusCard。
 *
 * 配色：
 *  - 用 primaryContainer / onPrimaryContainer，而不是 primary 实色
 *    实色在浅色主题下会变成一大片深蓝（看起来像"黑块"），
 *    primaryContainer 是 MD3 专门为这种大卡片准备的容器色，明暗都合适
 *  - 关闭状态用 surfaceContainerHigh + onSurface，保持中性
 *
 * 结构：
 *  上半 = 状态 + 主按钮
 *  下半 = 无（模式已统一为自动，不再提供切换）
 */
@Composable
fun GuardHeroCard(
    isActive: Boolean,
    isBusy: Boolean,
    mode: GuardMode,
    subtitle: String,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme

    val container by animateColorAsState(
        targetValue = if (isActive) cs.primaryContainer else cs.surfaceContainerHigh,
        animationSpec = tween(320),
        label = "heroBg"
    )
    val content by animateColorAsState(
        targetValue = if (isActive) cs.onPrimaryContainer else cs.onSurface,
        animationSpec = tween(320),
        label = "heroFg"
    )
    val contentSoft = content.copy(alpha = 0.68f)

    // 开启时图标轻微呼吸，关闭时静止
    val breath = rememberInfiniteTransition(label = "breath")
    val glow by breath.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )
    val shieldScale by animateFloatAsState(
        targetValue = if (isActive) 1f else 0.94f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "shieldScale"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = container,
        contentColor = content
    ) {
        Box(
            Modifier.drawBehind {
                // Nova 的同心圆环，只做很淡的层次，不抢内容
                val base = size.minDimension
                val cx = size.width - base * 0.14f
                val cy = base * 0.14f
                for (i in 1..3) {
                    drawCircle(
                        color = content.copy(alpha = 0.08f),
                        radius = base * (0.24f + i * 0.19f),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.5f)
                    )
                }
            }
        ) {
            Column(Modifier.fillMaxWidth()) {

                // ================= 上半：状态 + 主按钮 =================
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 148.dp)
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .graphicsLayer {
                                    scaleX = shieldScale
                                    scaleY = shieldScale
                                }
                                .clip(CircleShape)
                                .background(
                                    if (isActive) cs.primary.copy(alpha = 0.18f * glow)
                                    else content.copy(alpha = 0.10f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (isActive) cs.primary else content.copy(alpha = 0.75f),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (isActive) "防护运行中" else "防护未开启",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = contentSoft
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = onPrimaryAction,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isActive) cs.primary else cs.primary,
                            contentColor = cs.onPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = cs.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("处理中…", fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                if (isActive) "停止防护" else "开启防护",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
