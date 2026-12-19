package mio.lock.kill.ui.md3.page.setting.component

import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    description: String? = null,
    checked: Boolean,
    position: ItemPosition,
    onCheckedChange: (Boolean) -> Unit,
    onClick: (() -> Unit)? = null
) {
    SettingsItem(
        icon = icon,
        title = title,
        description = description,
        position = position,
        onClick = onClick,
        trailing = {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    )
}