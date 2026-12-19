package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MiuixWallpaperProtectRow(
    enabled: Boolean,
    protectEnabled: Boolean,
    hasProtected: Boolean,
    onOpenDialog: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDialog)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Outlined.Wallpaper,
            null,
            tint = if (enabled) colorScheme.onSurfaceVariantSummary
            else colorScheme.onSurfaceVariantSummary.copy(alpha = 0.4f),
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "壁纸保护",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) colorScheme.onSurface
                else colorScheme.onSurface.copy(alpha = 0.5f)
            )
            Text(
                when {
                    !hasProtected -> "点击设置保护壁纸"
                    protectEnabled -> "壁纸被改会自动恢复"
                    else -> "已设置，未开启"
                },
                fontSize = 12.sp,
                color = colorScheme.onSurfaceVariantSummary
            )
        }
        IconButton(
            onClick = onOpenDialog,
            enabled = enabled,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                Icons.Filled.Settings,
                "设置",
                tint = if (enabled) colorScheme.onSurfaceVariantSummary
                else colorScheme.onSurfaceVariantSummary.copy(alpha = 0.4f),
                modifier = Modifier.size(18.dp)
            )
        }
        Switch(
            checked = protectEnabled,
            onCheckedChange = onToggle,
            enabled = enabled
        )
    }
}