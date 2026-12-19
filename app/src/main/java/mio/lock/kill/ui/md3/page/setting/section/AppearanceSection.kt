package mio.lock.kill.ui.md3.page.setting.section

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import mio.lock.kill.ui.AppIcon
import mio.lock.kill.ui.AppIconManager
import mio.lock.kill.ui.MiuixThemeManager
import mio.lock.kill.ui.ThemeManager
import mio.lock.kill.ui.ThemeMode
import mio.lock.kill.ui.UiStyle
import mio.lock.kill.ui.md3.page.setting.component.ItemPosition
import mio.lock.kill.ui.md3.page.setting.component.MonetSeedPalette
import mio.lock.kill.ui.md3.page.setting.component.SettingsGroup
import mio.lock.kill.ui.md3.page.setting.component.SettingsItem
import mio.lock.kill.ui.md3.page.setting.component.SettingsSwitchItem

@Composable
fun AppearanceSection(
    onPickSeedColor: () -> Unit,
    onToast: (String) -> Unit = {}
) {
    val themeSettings by ThemeManager.settings.collectAsState()
    val themeMode = themeSettings.themeMode
    val useDynamicColor = themeSettings.useDynamicColor
    val useMonetSeed = themeSettings.useMonetSeed
    val monetSeedColor = themeSettings.monetSeedColor

    val uiStyle by MiuixThemeManager.uiStyle.collectAsState()

    var showUiStyleMenu by remember { mutableStateOf(false) }
    var showThemeModeMenu by remember { mutableStateOf(false) }
    var showIconMenu by remember { mutableStateOf(false) }

    // 液态玻璃底栏开关
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("lock_killer_settings", android.content.Context.MODE_PRIVATE)
    }
    var liquidGlassBar by remember {
        mutableStateOf(prefs.getBoolean("liquid_glass_bottom_bar", false))
    }
    var showLiquidGlassSettings by remember { mutableStateOf(false) }

    val showDynamicCard = !useMonetSeed
    val showMonetCard = !useDynamicColor

    SettingsGroup(title = "外观") {
        Box {
            SettingsItem(
                icon = Icons.Outlined.Style,
                title = "界面风格",
                description = uiStyle.label,
                position = ItemPosition.First,
                onClick = { showUiStyleMenu = true }
            )
            DropdownMenu(
                expanded = showUiStyleMenu,
                onDismissRequest = { showUiStyleMenu = false }
            ) {
                UiStyle.entries.forEach { style ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                style.label,
                                color = if (uiStyle == style) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            if (style == UiStyle.MIUIX) {
                                // Miuix 界面暂停开放：说明原因，避免被当成闪退/失效的 bug
                                onToast(
                                    "Miuix 界面暂未开放：液态玻璃底栏等新功能目前只在 md3 界面适配，Miuix 会在 md3 完善后统一更新"
                                )
                            } else {
                                MiuixThemeManager.setUiStyle(style)
                                showUiStyleMenu = false
                            }
                        },
                        leadingIcon = {
                            if (uiStyle == style) {
                                Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    )
                }
            }
        }

        // ---------- 应用图标切换 ----------
        // 图标项固定位于“界面风格”与“主题模式”之间，属于中段，不再动态判断
        Box {
            SettingsItem(
                icon = Icons.Outlined.Apps,
                title = "应用图标",
                description = AppIconManager.current.label,
                position = ItemPosition.Middle,
                onClick = { showIconMenu = true }
            )
            DropdownMenu(
                expanded = showIconMenu,
                onDismissRequest = { showIconMenu = false }
            ) {
                val ctx = LocalContext.current
                AppIcon.entries.forEach { icon ->
                    if (!AppIconManager.isAvailable(ctx, icon)) return@forEach
                    DropdownMenuItem(
                        text = {
                            Text(
                                icon.label,
                                color = if (AppIconManager.current == icon)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        leadingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // 图标缩略预览
                                val bmp = remember(icon) {
                                    runCatching {
                                        val res = ctx.resources.getIdentifier(
                                            icon.drawableName, "drawable", ctx.packageName
                                        )
                                        if (res == 0) null
                                        else {
                                            val d = androidx.core.content.ContextCompat.getDrawable(ctx, res)
                                            if (d == null) null else {
                                                val size = 96
                                                val b = android.graphics.Bitmap.createBitmap(
                                                    size, size, android.graphics.Bitmap.Config.ARGB_8888
                                                )
                                                val c = android.graphics.Canvas(b)
                                                c.drawColor(android.graphics.Color.TRANSPARENT)
                                                d.setBounds(0, 0, size, size)
                                                d.draw(c)
                                                b
                                            }
                                        }
                                    }.getOrNull()
                                }
                                if (bmp != null) {
                                    Icon(
                                        painter = androidx.compose.ui.graphics.painter.BitmapPainter(
                                            bmp.asImageBitmap()
                                        ),
                                        contentDescription = icon.label,
                                        tint = androidx.compose.ui.graphics.Color.Unspecified,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                if (AppIconManager.current == icon) {
                                    Icon(
                                        Icons.Filled.Check, null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        },
                        onClick = {
                            showIconMenu = false
                            val ok = AppIconManager.setIcon(icon)
                            if (ok) {
                                onToast("已切换到「${icon.label}」，桌面图标可能需要几秒刷新")
                            } else {
                                onToast("切换失败，请稍后重试")
                            }
                        }
                    )
                }
            }
        }

        Box {
            SettingsItem(
                icon = Icons.Outlined.Brightness6,
                title = "主题模式",
                description = themeMode.label,
                position = ItemPosition.Middle,
                onClick = { showThemeModeMenu = true }
            )
            DropdownMenu(
                expanded = showThemeModeMenu,
                onDismissRequest = { showThemeModeMenu = false }
            ) {
                ThemeMode.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                mode.label,
                                color = if (themeMode == mode) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            ThemeManager.setThemeMode(mode)
                            showThemeModeMenu = false
                        },
                        leadingIcon = {
                            if (themeMode == mode) {
                                Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showDynamicCard,
            enter = expandVertically(tween(280)) + fadeIn(tween(220, delayMillis = 60)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(140))
        ) {
            SettingsSwitchItem(
                icon = Icons.Outlined.Palette,
                title = "动态取色",
                description = "跟随系统壁纸颜色（Android 12+）",
                checked = useDynamicColor,
                position = ItemPosition.Middle,
                onCheckedChange = { enabled ->
                    ThemeManager.setUseDynamicColor(enabled)
                }
            )
        }

        AnimatedVisibility(
            visible = showMonetCard,
            enter = expandVertically(tween(280)) + fadeIn(tween(220, delayMillis = 60)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(140))
        ) {
            SettingsSwitchItem(
                icon = Icons.Outlined.ColorLens,
                title = "莫奈种子色",
                description = if (useMonetSeed) {
                    MonetSeedPalette.firstOrNull { it.second.toArgb() == monetSeedColor }?.first
                        ?: "自定义颜色"
                } else "点击选择颜色并启用",
                checked = useMonetSeed,
                position = ItemPosition.Last,
                onCheckedChange = { enabled ->
                    ThemeManager.setUseMonetSeed(enabled)
                    if (enabled && monetSeedColor == 0) {
                        onPickSeedColor()
                    }
                },
                onClick = onPickSeedColor
            )
        }

        SettingsSwitchItem(
            icon = Icons.Outlined.AutoAwesome,
            title = "液态玻璃底栏",
            description = "点击卡片调节折射 / 模糊等效果",
            checked = liquidGlassBar,
            position = ItemPosition.Last,
            onCheckedChange = { enabled ->
                liquidGlassBar = enabled
                prefs.edit().putBoolean("liquid_glass_bottom_bar", enabled).apply()
                onToast(if (enabled) "已启用液态玻璃底栏" else "已关闭，恢复标准导航栏")
            },
            onClick = { showLiquidGlassSettings = true }
        )
    }

    if (showLiquidGlassSettings) {
        val ctx = LocalContext.current
        val p = remember(ctx) {
            ctx.getSharedPreferences("lock_killer_settings", android.content.Context.MODE_PRIVATE)
        }
        var style by remember { mutableStateOf<mio.lock.kill.ui.miuix.liquid.LiquidGlassStyle>(mio.lock.kill.ui.miuix.component.readLiquidGlassStyle(p)) }
        mio.lock.kill.ui.miuix.component.LiquidGlassSettingsDialog(
            style = style,
            onChange = {
                style = it
                mio.lock.kill.ui.miuix.component.writeLiquidGlassStyle(p, it)
            },
            onDismiss = { showLiquidGlassSettings = false }
        )
    }
}
