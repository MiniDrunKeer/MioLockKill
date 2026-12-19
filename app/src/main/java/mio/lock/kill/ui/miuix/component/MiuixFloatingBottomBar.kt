package mio.lock.kill.ui.miuix.component

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import mio.lock.kill.ui.miuix.liquid.IosLiquidGlassNavigationBar
import mio.lock.kill.ui.miuix.liquid.LiquidGlassColors
import mio.lock.kill.ui.miuix.liquid.LiquidGlassStyle
import mio.lock.kill.ui.miuix.liquid.LocalLiquidGlassColors
import mio.lock.kill.ui.miuix.liquid.LocalLiquidGlassStyle
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 悬浮底栏标签。 */
data class FloatingBarTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

/**
 * 液态玻璃底栏（带效果设置）。
 *
 * 使用 compose-miuix-ui/miuix 示例的 [IosLiquidGlassNavigationBar]（Apache-2.0）。
 * 长按玻璃底座弹出参数面板，可调折射/模糊/底色；面板内有「恢复默认」。
 *
 * @param colors 可选色板；不传则跟随 MaterialTheme
 */
@Composable
fun BoxScope.LiquidGlassBottomBar(
    tabs: List<FloatingBarTab>,
    currentPage: Int,
    onSelect: (Int) -> Unit,
    backdrop: LayerBackdrop?,
    isBlurActive: Boolean = true,
    colors: LiquidGlassColors? = null,
) {
    if (tabs.isEmpty()) return

    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("lock_killer_settings", android.content.Context.MODE_PRIVATE)
    }

    // 参数持久化：读一次，并监听变化，这样设置页改完底栏会实时刷新
    var style by remember {
        mutableStateOf(readLiquidGlassStyle(prefs))
    }
    DisposableEffect(prefs) {
        val l = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key != null && key.startsWith("lg_")) {
                style = readLiquidGlassStyle(prefs)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(l)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(l) }
    }
    var showSettings by remember { mutableStateOf(false) }

    val items = remember(tabs) {
        tabs.map { NavigationItem(label = it.label, icon = it.selectedIcon) }
    }

    CompositionLocalProvider(
        LocalLiquidGlassStyle provides style,
        LocalLiquidGlassColors provides colors,
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = 12.dp + WindowInsets.navigationBars.asPaddingValues()
                        .calculateBottomPadding()
                )
        ) {
            IosLiquidGlassNavigationBar(
                items = items,
                selectedIndex = currentPage,
                onItemClick = onSelect,
                backdrop = backdrop,
                isBlurActive = isBlurActive && backdrop != null,
                // 点击玻璃底座空白处打开效果设置
                onBarClick = { showSettings = true }
            )
        }
    }

    if (showSettings) {
        LiquidGlassSettingsDialog(
            style = style,
            onChange = {
                style = it
                writeLiquidGlassStyle(prefs, it)
            },
            onDismiss = { showSettings = false }
        )
    }
}

internal fun readLiquidGlassStyle(prefs: android.content.SharedPreferences): LiquidGlassStyle {
    val d = LiquidGlassStyle.Default
    return LiquidGlassStyle(
        refractionHeight = prefs.getFloat("lg_refraction_height", d.refractionHeight),
        refractionAmount = prefs.getFloat("lg_refraction_amount", d.refractionAmount),
        containerAlpha = prefs.getFloat("lg_container_alpha", d.containerAlpha),
        blurRadius = prefs.getFloat("lg_blur_radius", d.blurRadius),
        indicatorRefractionHeight =
            prefs.getFloat("lg_indicator_height", d.indicatorRefractionHeight),
        indicatorRefractionAmount =
            prefs.getFloat("lg_indicator_amount", d.indicatorRefractionAmount),
    )
}

internal fun writeLiquidGlassStyle(prefs: android.content.SharedPreferences, s: LiquidGlassStyle) {
    prefs.edit()
        .putFloat("lg_refraction_height", s.refractionHeight)
        .putFloat("lg_refraction_amount", s.refractionAmount)
        .putFloat("lg_container_alpha", s.containerAlpha)
        .putFloat("lg_blur_radius", s.blurRadius)
        .putFloat("lg_indicator_height", s.indicatorRefractionHeight)
        .putFloat("lg_indicator_amount", s.indicatorRefractionAmount)
        .apply()
}

/**
 * Miuix 界面底栏包装。
 *
 * 色板显式使用 Miuix 主题，不继承 MaterialTheme。
 *
 * 注意：传入 [androidx.compose.foundation.pager.PagerState.targetPage] 而不是 currentPage。
 * animateToPage 是动画滚动，currentPage 会依次经过中间页（3→1 时会先变 2），
 * 每帧回传会导致把中途页当成一次选择，表现为「从第三个跳到第一个却停在第二个」。
 * targetPage 只反映最终目标，动画途中不变。
 */
@Composable
fun BoxScope.MiuixFloatingBottomBar(
    mainPagerState: mio.lock.kill.ui.miuix.MainPagerState,
    backdrop: LayerBackdrop?
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("lock_killer_settings", android.content.Context.MODE_PRIVATE)
    }
    val liquidGlass = remember(prefs) {
        prefs.getBoolean("liquid_glass_bottom_bar", true)
    }
    val tabs = remember {
        mio.lock.kill.ui.miuix.MiuixMainTab.entries.map {
            FloatingBarTab(it.label, it.selectedIcon, it.unselectedIcon)
        }
    }
    val miuixColors = LiquidGlassColors(
        accent = MiuixTheme.colorScheme.primary,
        selectedContent = MiuixTheme.colorScheme.onSurface,
        content = MiuixTheme.colorScheme.onSurfaceContainerVariant,
        container = MiuixTheme.colorScheme.surfaceContainer,
    )
    LiquidGlassBottomBar(
        tabs = tabs,
        currentPage = mainPagerState.pagerState.targetPage,
        onSelect = { mainPagerState.animateToPage(it) },
        backdrop = backdrop,
        isBlurActive = liquidGlass,
        colors = miuixColors
    )
}
