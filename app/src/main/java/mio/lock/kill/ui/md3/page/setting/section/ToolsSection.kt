package mio.lock.kill.ui.md3.page.setting.section

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.runtime.Composable
import mio.lock.kill.ui.md3.page.setting.component.ItemPosition
import mio.lock.kill.ui.md3.page.setting.component.SettingsGroup
import mio.lock.kill.ui.md3.page.setting.component.SettingsItem

@Composable
fun ToolsSection(
    onOpenLog: () -> Unit,
    onOpenBackup: () -> Unit,
) {
    SettingsGroup(title = "工具") {
        SettingsItem(
            icon = Icons.Outlined.Receipt,
            title = "运行日志",
            description = "查看拦截、服务、授权记录",
            position = ItemPosition.First,
            onClick = onOpenLog
        )
        SettingsItem(
            icon = Icons.Outlined.Backup,
            title = "备份与恢复",
            description = "导出、导入配置，生成诊断报告",
            position = ItemPosition.Last,
            onClick = onOpenBackup
        )
    }
}
