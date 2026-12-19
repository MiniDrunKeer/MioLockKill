package mio.lock.kill.ui.common.effect.impl

import android.content.Context
import android.view.View
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import mio.lock.kill.ui.common.effect.BaseBlockEffect
import mio.lock.kill.ui.common.effect.BlockEffectType
import mio.lock.kill.ui.common.effect.ColorSlot
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * Miuix 风格拦截特效。
 * 扁平、留白多、圆角大、颜色跟随系统深色/浅色。
 */
class MiuixBlockEffect : BaseBlockEffect() {

    override val id: String = "miuix"
    override val displayName: String = "Miuix 简约"
    override val description: String = "Miuix 风格 · 扁平留白 · 大圆角"

    override fun buildOverlayView(
        context: Context,
        type: BlockEffectType,
        durationMs: Long
    ): View {
        val owner = currentLifecycleOwner() ?: error("LifecycleOwner null")

        return ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val isDark = isSystemInDarkTheme()
                val controller = ThemeController(
                    colorSchemeMode = if (isDark) ColorSchemeMode.Dark else ColorSchemeMode.Light,
                    isDark = isDark
                )
                MiuixTheme(controller = controller) {
                    var visible by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { visible = true }

                    MiuixFullScreenContent(
                        type = type,
                        visible = visible,
                        onClose = { dismiss() }
                    )
                }
            }
        }
    }
}

// ============================================================
// Miuix 全屏内容
// ============================================================
@Composable
private fun MiuixFullScreenContent(
    type: BlockEffectType,
    visible: Boolean,
    onClose: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme

    val accent = when (type.slot) {
        ColorSlot.PRIMARY -> colorScheme.primary
        ColorSlot.TERTIARY -> colorScheme.primary
        ColorSlot.ERROR -> colorScheme.error
    }
    val accentContainer = when (type.slot) {
        ColorSlot.PRIMARY -> colorScheme.primaryContainer
        ColorSlot.TERTIARY -> colorScheme.primaryContainer
        ColorSlot.ERROR -> colorScheme.errorContainer
    }
    val onAccentContainer = when (type.slot) {
        ColorSlot.PRIMARY -> colorScheme.onPrimaryContainer
        ColorSlot.TERTIARY -> colorScheme.onPrimaryContainer
        ColorSlot.ERROR -> colorScheme.onErrorContainer
    }

    val cardOffset by animateDpAsState(
        targetValue = if (visible) 0.dp else 40.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "cardOffset"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(320, easing = LinearOutSlowInEasing),
        label = "cardAlpha"
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(240, easing = LinearOutSlowInEasing),
        label = "scrim"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.7f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "iconScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background.copy(alpha = 0.92f * scrimAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .offset(y = cardOffset)
                .alpha(cardAlpha),
            cornerRadius = 28.dp,
            insideMargin = PaddingValues(0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .scale(iconScale)
                        .clip(RoundedCornerShape(28.dp))
                        .background(accentContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = type.icon,
                        contentDescription = null,
                        tint = onAccentContainer,
                        modifier = Modifier.size(48.dp)
                    )
                }

                Spacer(Modifier.height(28.dp))

                Text(
                    text = type.title,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = type.subtitle,
                    fontSize = 14.sp,
                    color = colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(28.dp))

                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent)
                )

                Spacer(Modifier.height(24.dp))

                Text(
                    text = "点击任意位置关闭",
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center
                )
            }
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(24.dp)
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "关闭",
                tint = colorScheme.onBackground,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}