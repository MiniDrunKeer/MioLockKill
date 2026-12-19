package mio.lock.kill.ui.miuix.page.setting.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mio.lock.kill.ui.MiuixThemeManager
import mio.lock.kill.ui.ThemeManager
import mio.lock.kill.ui.ThemeMode
import mio.lock.kill.ui.UiStyle
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.ListPopupDefaults
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import top.yukonga.miuix.kmp.window.WindowListPopup

/**
 * 外观分组。
 * 包含：界面风格 / 主题模式 / 动态取色 / 莫奈种子色（含 spec/style）。
 *
 * @param onPickSeedColor 点"莫奈种子色"那一行或开关打开且无色时，由主入口弹颜色选择 Dialog
 */
@Composable
fun MiuixAppearanceSection(
    onPickSeedColor: (Color) -> Unit
) {
    val themeSettings by ThemeManager.settings.collectAsStateWithLifecycle()
    val themeMode = themeSettings.themeMode
    val useDynamicColor = themeSettings.useDynamicColor
    val useMonetSeed = themeSettings.useMonetSeed
    val monetSeedColor = themeSettings.monetSeedColor

    val uiStyle by MiuixThemeManager.uiStyle.collectAsStateWithLifecycle()
    val colorSpec by MiuixThemeManager.colorSpec.collectAsStateWithLifecycle()
    val paletteStyle by MiuixThemeManager.paletteStyle.collectAsStateWithLifecycle()

    var showUiStylePopup by remember { mutableStateOf(false) }
    var showThemeModePopup by remember { mutableStateOf(false) }
    var showColorSpecPopup by remember { mutableStateOf(false) }
    var showPaletteStylePopup by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp),
        insideMargin = PaddingValues(0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // ---- 界面风格 ----
            Box {
                MiuixCardClickable(
                    icon = Icons.Outlined.Style,
                    title = "界面风格",
                    summary = uiStyle.label,
                    onClick = { showUiStylePopup = true }
                )
                WindowListPopup(
                    show = showUiStylePopup,
                    popupPositionProvider = ListPopupDefaults.ContextMenuPositionProvider,
                    alignment = PopupPositionProvider.Align.TopEnd,
                    onDismissRequest = { showUiStylePopup = false }
                ) {
                    ListPopupColumn {
                        UiStyle.entries.forEachIndexed { index, style ->
                            DropdownImpl(
                                text = style.label,
                                optionSize = UiStyle.entries.size,
                                isSelected = uiStyle == style,
                                onSelectedIndexChange = { selectedIndex ->
                                    MiuixThemeManager.setUiStyle(UiStyle.entries[selectedIndex])
                                    showUiStylePopup = false
                                },
                                index = index
                            )
                        }
                    }
                }
            }

            // ---- 主题模式 ----
            Box {
                MiuixCardClickable(
                    icon = Icons.Outlined.Brightness6,
                    title = "主题模式",
                    summary = themeMode.label,
                    onClick = { showThemeModePopup = true }
                )
                WindowListPopup(
                    show = showThemeModePopup,
                    popupPositionProvider = ListPopupDefaults.ContextMenuPositionProvider,
                    alignment = PopupPositionProvider.Align.TopEnd,
                    onDismissRequest = { showThemeModePopup = false }
                ) {
                    ListPopupColumn {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            DropdownImpl(
                                text = mode.label,
                                optionSize = ThemeMode.entries.size,
                                isSelected = themeMode == mode,
                                onSelectedIndexChange = { selectedIndex ->
                                    ThemeManager.setThemeMode(ThemeMode.entries[selectedIndex])
                                    showThemeModePopup = false
                                },
                                index = index
                            )
                        }
                    }
                }
            }

            // ---- 动态取色 ----
            MiuixSwitchRow(
                icon = Icons.Outlined.Palette,
                title = "动态取色",
                description = "跟随系统壁纸颜色（Android 12+）",
                checked = useDynamicColor,
                onCheckedChange = { ThemeManager.setUseDynamicColor(it) }
            )

            // ---- 莫奈种子色 ----
            MiuixCardClickable(
                icon = Icons.Outlined.ColorLens,
                title = "莫奈种子色",
                summary = if (useMonetSeed) "点击选择颜色" else "点击启用并选择颜色",
                onClick = {
                    val argb = if (monetSeedColor != 0) monetSeedColor else 0xFF6750A4.toInt()
                    onPickSeedColor(Color(argb))
                },
                trailing = {
                    top.yukonga.miuix.kmp.basic.Switch(
                        checked = useMonetSeed,
                        onCheckedChange = { enabled ->
                            ThemeManager.setUseMonetSeed(enabled)
                            if (enabled && monetSeedColor == 0) {
                                onPickSeedColor(Color(0xFF6750A4))
                            }
                        }
                    )
                }
            )

            // ---- 色彩规范（仅种子色开启时显示）----
            if (useMonetSeed) {
                Box {
                    MiuixCardClickable(
                        icon = Icons.Outlined.Tune,
                        title = "色彩规范",
                        summary = colorSpecLabel(colorSpec),
                        onClick = { showColorSpecPopup = true }
                    )
                    WindowListPopup(
                        show = showColorSpecPopup,
                        popupPositionProvider = ListPopupDefaults.ContextMenuPositionProvider,
                        alignment = PopupPositionProvider.Align.TopEnd,
                        onDismissRequest = { showColorSpecPopup = false }
                    ) {
                        ListPopupColumn {
                            ThemeColorSpec.entries.forEachIndexed { index, spec ->
                                DropdownImpl(
                                    text = colorSpecLabel(spec),
                                    optionSize = ThemeColorSpec.entries.size,
                                    isSelected = colorSpec == spec,
                                    onSelectedIndexChange = { selectedIndex ->
                                        MiuixThemeManager.setColorSpec(ThemeColorSpec.entries[selectedIndex])
                                        showColorSpecPopup = false
                                    },
                                    index = index
                                )
                            }
                        }
                    }
                }

                // ---- 调色板风格 ----
                Box {
                    MiuixCardClickable(
                        icon = Icons.Outlined.Waves,
                        title = "调色板风格",
                        summary = paletteStyleLabel(paletteStyle),
                        onClick = { showPaletteStylePopup = true }
                    )
                    WindowListPopup(
                        show = showPaletteStylePopup,
                        popupPositionProvider = ListPopupDefaults.ContextMenuPositionProvider,
                        alignment = PopupPositionProvider.Align.TopEnd,
                        onDismissRequest = { showPaletteStylePopup = false }
                    ) {
                        ListPopupColumn {
                            ThemePaletteStyle.entries.forEachIndexed { index, style ->
                                DropdownImpl(
                                    text = paletteStyleLabel(style),
                                    optionSize = ThemePaletteStyle.entries.size,
                                    isSelected = paletteStyle == style,
                                    onSelectedIndexChange = { selectedIndex ->
                                        MiuixThemeManager.setPaletteStyle(ThemePaletteStyle.entries[selectedIndex])
                                        showPaletteStylePopup = false
                                    },
                                    index = index
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun colorSpecLabel(spec: ThemeColorSpec): String = when (spec) {
    ThemeColorSpec.Spec2021 -> "Material 2021"
    ThemeColorSpec.Spec2025 -> "Material 2025"
}

private fun paletteStyleLabel(style: ThemePaletteStyle): String = when (style) {
    ThemePaletteStyle.TonalSpot -> "柔和（默认）"
    ThemePaletteStyle.Neutral -> "中性"
    ThemePaletteStyle.Vibrant -> "鲜艳"
    ThemePaletteStyle.Expressive -> "表现力"
    ThemePaletteStyle.Rainbow -> "彩虹"
    ThemePaletteStyle.FruitSalad -> "果味"
    ThemePaletteStyle.Monochrome -> "单色"
    ThemePaletteStyle.Fidelity -> "忠实"
    ThemePaletteStyle.Content -> "内容"
}