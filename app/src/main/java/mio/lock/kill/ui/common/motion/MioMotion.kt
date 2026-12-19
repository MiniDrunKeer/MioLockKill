package mio.lock.kill.ui.common.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 统一的动效定义。
 *
 * 设计原则：
 *  - 只用位移动画（elevation / scale / alpha），不做渐变、不做装饰性光效
 *  - 时长统一在 200~400ms，符合 MD3 motion 规范
 *  - 强调"物理感"：用 spring 而非线性插值
 */
object MioMotion {

    /** 标准时长 */
    const val DURATION_FAST = 150
    const val DURATION_STANDARD = 280
    const val DURATION_EMPHASIS = 400

    /** 标准缓动 */
    fun <T> standard() = tween<T>(DURATION_STANDARD, easing = FastOutSlowInEasing)
    fun <T> fast() = tween<T>(DURATION_FAST, easing = FastOutSlowInEasing)
    fun <T> emphasis() = tween<T>(DURATION_EMPHASIS, easing = FastOutSlowInEasing)

    /** 按压回弹 */
    fun <T> press() = spring<T>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    /** 常规弹性 */
    fun <T> gentle() = spring<T>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessLow
    )
}

/**
 * 按压缩放修饰符。
 *
 * 用于卡片、按钮，提供"可点击"的物理反馈。
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = MioMotion.press(),
        label = "pressScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 入场动画：淡入 + 上移。
 *
 * @param delayMillis 延迟，用于列表项的逐项入场
 */
fun Modifier.enterFadeUp(
    index: Int = 0,
    delayMillis: Int = 60,
    offsetY: Dp = 16.dp
): Modifier = composed {
    var appeared by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay((index * delayMillis).toLong())
        appeared = true
        progress.animateTo(1f, MioMotion.standard())
    }

    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * offsetY.toPx()
    }
}

/**
 * 呼吸动画：透明度在给定区间内缓慢循环。
 *
 * 用于"正在防护"等状态指示，克制且有生命感。
 */
@Composable
fun rememberBreathingAlpha(
    min: Float = 0.55f,
    max: Float = 1f,
    durationMillis: Int = 1800,
    enabled: Boolean = true
): State<Float> {
    if (!enabled) {
        return remember { mutableStateOf(1f) }
    }
    val transition = rememberInfiniteTransition(label = "breathing")
    return transition.animateFloat(
        initialValue = min,
        targetValue = max,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathingAlpha"
    )
}

/**
 * 旋转动画：用于加载指示。
 */
@Composable
fun rememberSpin(enabled: Boolean = true): State<Float> {
    val transition = rememberInfiniteTransition(label = "spin")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinAngle"
    )
}

/**
 * 数值滚动：数字变化时平滑过渡。
 */
@Composable
fun rememberAnimatedCount(target: Int, durationMillis: Int = MioMotion.DURATION_STANDARD): State<Float> {
    val value by animateFloatAsState(
        targetValue = target.toFloat(),
        animationSpec = tween(durationMillis, easing = FastOutSlowInEasing),
        label = "animatedCount"
    )
    return remember(value) { mutableStateOf(value) }
}
