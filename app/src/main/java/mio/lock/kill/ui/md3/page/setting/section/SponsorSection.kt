package mio.lock.kill.ui.md3.page.setting.section

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.People
import androidx.compose.runtime.Composable
import mio.lock.kill.ui.md3.page.setting.component.ItemPosition
import mio.lock.kill.ui.md3.page.setting.component.SettingsGroup
import mio.lock.kill.ui.md3.page.setting.component.SettingsItem

@Composable
fun SponsorSection(
    onOpenDialog: () -> Unit,
    onOpenList: () -> Unit
) {
    SettingsGroup(title = "赞助") {
        SettingsItem(
            icon = Icons.Outlined.Favorite,
            title = "请作者喝咖啡",
            description = "点击查看赞助码",
            position = ItemPosition.First,
            onClick = onOpenDialog
        )
        SettingsItem(
            icon = Icons.Outlined.People,
            title = "赞助列表",
            description = "感谢所有支持者",
            position = ItemPosition.Last,
            onClick = onOpenList
        )
    }
}