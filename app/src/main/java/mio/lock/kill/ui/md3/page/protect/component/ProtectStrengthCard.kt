package mio.lock.kill.ui.md3.page.protect.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mio.lock.kill.core.protect.ProtectScore
import kotlin.math.PI
import kotlin.math.sin

/**
 * 拦截强度 —— 页面的【附加信息】卡片，不是主角。
 *
 * 视觉上刻意做轻：
 *  - surfaceContainerLow 淡底，22dp 圆角，和 Nova 的列表卡一致
 *  - 分数用 titleLarge，不做超大字号
 *  - 进度条细一点（6dp）
 *  - 只在满分时才用主题色强调 + 波浪
 *
 * 交互：
 *  - 点击展开明细
 *  - 长按打开完整明细弹窗
 */
@Composable
fun ProtectStrengthCard(
    score: ProtectScore.Result,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onShowDetail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme

    // 附加信息：默认中性色，只有满分才强调
    val accent = if (score.isFull) cs.primary else cs.onSurfaceVariant

    val target = score.percent.coerceIn(0f, 1f)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(target) {
        progress.animateTo(
            targetValue = target,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    val wave = rememberInfiniteTransition(label = "wave")
    val phase by wave.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    val pulse by wave.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onToggleExpand() },
                    onLongPress = { onShowDetail() }
                )
            },
        shape = RoundedCornerShape(22.dp),
        color = cs.surfaceContainerLow,
        contentColor = cs.onSurface
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {

            // ---- 一行：标题 + 分数 + 提示 ----
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "拦截强度",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            score.level,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (score.isFull) cs.primary else cs.onSurfaceVariant
                        )
                    }
                    if (!expanded) {
                        Text(
                            "点击展开 · 长按看明细",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant.copy(alpha = 0.75f)
                        )
                    }
                }
                Text(
                    score.total.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(
                    "/" + score.max,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(start = 1.dp, bottom = 3.dp)
                )
            }

            Spacer(Modifier.height(10.dp))

            StrengthBar(
                progress = progress.value,
                isFull = score.isFull,
                phase = phase,
                pulse = pulse,
                accent = if (score.isFull) cs.primary else cs.onSurfaceVariant,
                track = cs.surfaceContainerHighest
            )

            if (expanded) {
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    score.items.forEach { item ->
                        ScoreRow(item, cs.primary, cs.onSurfaceVariant)
                    }
                }
        }
    }
}
}

/**
 * 拦截强度进度条。
 *
 * 未满：普通圆角实心条（原样式，保持简洁）。
 * 已满：切成 Material3 的波浪进度条，线宽更粗，以突出"满格"状态。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StrengthBar(
    progress: Float,
    isFull: Boolean,
    phase: Float,
    pulse: Float,
    accent: Color,
    track: Color
) {
    val p = progress.coerceIn(0f, 1f)

    if (isFull) {
        LinearWavyProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp),
            color = accent,
            trackColor = track,
            amplitude = 2f,
            wavelength = 26.dp,
            waveSpeed = 8.dp
        )
    } else {
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(track)
        ) {
            Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                val h = size.height
                val filled = size.width * p
                if (filled <= 0f) return@Canvas
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(accent.copy(alpha = 0.75f), accent)
                    ),
                    size = Size(filled, h),
                    cornerRadius = CornerRadius(h / 2)
                )
            }
        }
    }
}

/** 明细单行 */
@Composable
private fun ScoreRow(
    item: ProtectScore.Item,
    accent: Color,
    muted: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(6.dp)) {
            drawCircle(
                color = if (item.achieved) accent else muted.copy(alpha = 0.4f),
                radius = size.minDimension / 2
            )
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.label,
                style = MaterialTheme.typography.bodySmall,
                color = if (item.achieved) MaterialTheme.colorScheme.onSurface else muted
            )
            if (!item.achieved && item.action.isNotBlank()) {
                Text(
                    item.action,
                    style = MaterialTheme.typography.labelSmall,
                    color = muted.copy(alpha = 0.8f)
                )
            }
        }
        Text(
            "+" + item.current,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (item.achieved) accent else muted.copy(alpha = 0.6f)
        )
    }
}
