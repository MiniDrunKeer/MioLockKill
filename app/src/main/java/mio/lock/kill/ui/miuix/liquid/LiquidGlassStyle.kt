package mio.lock.kill.ui.miuix.liquid

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 液态玻璃底栏的取色方案。
 *
 * md3 界面传 Material 色板，Miuix 界面传 Miuix 色板，
 * 避免两套主题体系互相串色。
 */
@Immutable
data class LiquidGlassColors(
    val accent: Color,
    val selectedContent: Color,
    val content: Color,
    val container: Color,
)

/** 当前界面使用的色板；为 null 时回落 MaterialTheme。 */
val LocalLiquidGlassColors = staticCompositionLocalOf<LiquidGlassColors?> { null }

/**
 * 液态玻璃的视觉效果参数。
 *
 * 全部带默认值，默认即上游示例的效果。
 */
@Immutable
data class LiquidGlassStyle(
    /** 边缘折射深度（dp），越大边缘扭曲范围越宽 */
    val refractionHeight: Float = 24f,
    /** 边缘折射强度（dp），越大扭曲越明显 */
    val refractionAmount: Float = 24f,
    /** 玻璃底色的不透明度 0..1，越大越"实"、折射越被压制 */
    val containerAlpha: Float = 0.18f,
    /** 背景模糊半径（dp），0 表示不模糊 */
    val blurRadius: Float = 6f,
    /** 指示器按下时的折射深度倍率 */
    val indicatorRefractionHeight: Float = 10f,
    /** 指示器按下时的折射强度倍率 */
    val indicatorRefractionAmount: Float = 14f,
) {
    companion object {
        val Default = LiquidGlassStyle()
    }
}

/** 当前应用的玻璃参数。 */
val LocalLiquidGlassStyle = staticCompositionLocalOf { LiquidGlassStyle.Default }

/** dp 转 float 换算用，避免各处重复写 toPx。 */
internal inline val Float.dpValue get() = this.dp
