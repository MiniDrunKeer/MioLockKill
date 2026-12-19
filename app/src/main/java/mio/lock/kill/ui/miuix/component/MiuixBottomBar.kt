package mio.lock.kill.ui.miuix.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import mio.lock.kill.ui.miuix.MiuixMainTab
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixBottomBar(
    backdrop: LayerBackdrop?,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit
) {
    val barColor = if (backdrop != null) Color.Transparent else MiuixTheme.colorScheme.surface
    Box(
        modifier = Modifier
            .then(
                if (backdrop != null) {
                    Modifier.textureBlur(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        blurRadius = 25f,
                        colors = BlurColors(
                            blendColors = listOf(
                                BlendColorEntry(color = MiuixTheme.colorScheme.surface.copy(0.8f))
                            )
                        )
                    )
                } else Modifier
            )
            .background(barColor)
    ) {
        NavigationBar(color = barColor) {
            MiuixMainTab.entries.forEachIndexed { index, tab ->
                NavigationBarItem(
                    selected = selectedTabIndex == index,
                    onClick = { onTabSelected(index) },
                    icon = if (selectedTabIndex == index) tab.selectedIcon else tab.unselectedIcon,
                    label = tab.label
                )
            }
        }
    }
}