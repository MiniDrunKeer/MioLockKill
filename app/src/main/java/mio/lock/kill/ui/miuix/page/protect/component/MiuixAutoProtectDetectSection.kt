package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Window
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mio.lock.kill.ui.common.viewmodel.protect.AutoProtectState
import mio.lock.kill.ui.miuix.page.protect.component.MiuixDetectSwitchRow
import mio.lock.kill.ui.miuix.page.protect.component.MiuixWallpaperProtectRow
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

@Composable
fun MiuixAutoProtectDetectSection(
    autoState: AutoProtectState,
    onToggleVolume: (Boolean) -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onToggleA11y: (Boolean) -> Unit,
    onOpenWallpaper: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        colors = CardDefaults.defaultColors(color = colorScheme.surfaceContainerHighest),
        insideMargin = PaddingValues(0.dp)
    ) {
        Column(Modifier.fillMaxWidth()) {
            MiuixDetectSwitchRow(
                icon = Icons.Outlined.VolumeUp,
                title = "音量修改检测",
                description = "检测后台应用偷偷调节音量",
                checked = autoState.volumeDetectEnabled,
                enabled = autoState.isActive,
                onCheckedChange = onToggleVolume
            )
            Divider()
            MiuixDetectSwitchRow(
                icon = Icons.Outlined.Window,
                title = "悬浮窗检测",
                description = "检测全屏悬浮窗锁机",
                checked = autoState.overlayDetectEnabled,
                enabled = autoState.isActive,
                onCheckedChange = onToggleOverlay
            )
            Divider()
            MiuixDetectSwitchRow(
                icon = Icons.Outlined.Accessibility,
                title = "无障碍弹窗检测",
                description = "检测无障碍浮窗锁机",
                checked = autoState.a11yOverlayDetectEnabled,
                enabled = autoState.isActive,
                onCheckedChange = onToggleA11y
            )
            Divider()
            MiuixWallpaperProtectRow(
                enabled = autoState.isActive,
                protectEnabled = autoState.wallpaperProtectEnabled,
                hasProtected = autoState.hasProtectedWallpaper,
                onOpenDialog = onOpenWallpaper,
                onToggle = { onOpenWallpaper() }
            )
        }
    }
}

@Composable
private fun Divider() {
    androidx.compose.material3.HorizontalDivider(
        color = colorScheme.onSurface.copy(alpha = 0.1f),
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}
