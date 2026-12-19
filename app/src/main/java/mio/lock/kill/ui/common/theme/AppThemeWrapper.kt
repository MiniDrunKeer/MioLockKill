package mio.lock.kill.ui.common.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import mio.lock.kill.ui.MiuixThemeManager
import mio.lock.kill.ui.ThemeManager
import mio.lock.kill.ui.ThemeMode
import mio.lock.kill.ui.UiStyle
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * 统一的主题 / 皮肤包装。
 *
 * 三处 Activity 共用（MainActivity / ApkTool / AppSelectorActivity）：
 *  - 收集 ThemeManager / MiuixThemeManager 的状态
 *  - 判断 isDark
 *  - 按 uiStyle 分发到 MD3 或 Miuix
 *  - 提供 NavigationEventDispatcherOwner（WindowDialog 需要）
 *  - 补 Miuix 种子色（keyColor / colorSpec / paletteStyle）
 */
@Composable
fun AppThemeWrapper(
    content: @Composable () -> Unit
) {
    val themeSettings by ThemeManager.settings.collectAsState()
    val uiStyle by MiuixThemeManager.uiStyle.collectAsState()
    val miuixColorSpec by MiuixThemeManager.colorSpec.collectAsState()
    val miuixPaletteStyle by MiuixThemeManager.paletteStyle.collectAsState()

    val isDark = when (themeSettings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val navigationEventDispatcher = remember { NavigationEventDispatcher() }

    when (uiStyle) {
        UiStyle.MD3 -> {
            val colorScheme = rememberAppColorScheme(themeSettings, isDark)

            MaterialTheme(colorScheme = colorScheme) {
                ProvideNavigationEventDispatcher(navigationEventDispatcher) {
                    content()
                }
            }
        }

        UiStyle.MIUIX -> {
            // ★ 种子色支持
            val hasSeedColor = themeSettings.useMonetSeed && themeSettings.monetSeedColor != 0
            val useMonet = themeSettings.useDynamicColor || hasSeedColor

            val colorSchemeMode = when (themeSettings.themeMode) {
                ThemeMode.LIGHT -> if (useMonet) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
                ThemeMode.DARK -> if (useMonet) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
                ThemeMode.SYSTEM -> if (useMonet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
            }

            val keyColor = if (hasSeedColor) Color(themeSettings.monetSeedColor) else null

            val controller = ThemeController(
                colorSchemeMode = colorSchemeMode,
                keyColor = keyColor,
                colorSpec = miuixColorSpec,
                paletteStyle = miuixPaletteStyle,
                isDark = isDark
            )

            MiuixTheme(controller = controller) {
                ProvideNavigationEventDispatcher(navigationEventDispatcher) {
                    content()
                }
            }
        }
    }
}

/**
 * 两套皮肤都需要提供 NavigationEventDispatcherOwner，抽出来避免重复。
 */
@Composable
private fun ProvideNavigationEventDispatcher(
    dispatcher: NavigationEventDispatcher,
    content: @Composable () -> Unit
) {
    val owner = remember(dispatcher) {
        object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = dispatcher
        }
    }
    CompositionLocalProvider(
        LocalNavigationEventDispatcherOwner provides owner,
        content = content
    )
}