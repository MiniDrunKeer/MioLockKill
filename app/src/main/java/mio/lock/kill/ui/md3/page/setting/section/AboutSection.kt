package mio.lock.kill.ui.md3.page.setting.section

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mio.lock.kill.ui.common.data.QQGroups
import mio.lock.kill.ui.common.legal.LegalEntriesWithDialog
import mio.lock.kill.ui.md3.page.setting.component.ItemPosition
import mio.lock.kill.ui.md3.page.setting.component.SettingsGroup
import mio.lock.kill.ui.md3.page.setting.component.SettingsItem

@Composable
fun AboutSection(
    onJoinQQ: () -> Unit
) {
    SettingsGroup(title = "关于") {
        SettingsItem(
            icon = Icons.Filled.Person,
            title = "加入交流群",
            description = "${QQGroups.ALL.size} 个群可加入",
            position = ItemPosition.Single,
            onClick = onJoinQQ
        )
    }

    // 用户协议 / 隐私政策 / 开源许可
    SettingsGroup(title = "协议与开源") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
        ) {
            LegalEntriesWithDialog()
        }
    }
}
