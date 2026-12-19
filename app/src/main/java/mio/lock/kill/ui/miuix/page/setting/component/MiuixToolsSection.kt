package mio.lock.kill.ui.miuix.page.setting.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card

@Composable
fun MiuixToolsSection(
    onOpenLog: () -> Unit,
    onOpenBackup: () -> Unit,
) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp),
        insideMargin = PaddingValues(0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MiuixCardClickable(
                icon = Icons.Outlined.Receipt,
                title = "运行日志",
                summary = "查看拦截、服务、授权记录",
                onClick = onOpenLog
            )
            MiuixCardClickable(
                icon = Icons.Outlined.Backup,
                title = "备份与恢复",
                summary = "导出/导入配置，生成诊断报告",
                onClick = onOpenBackup
            )
        }
    }
}
