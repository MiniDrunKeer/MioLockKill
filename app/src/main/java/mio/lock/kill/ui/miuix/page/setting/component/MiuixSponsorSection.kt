package mio.lock.kill.ui.miuix.page.setting.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.People
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card

@Composable
fun MiuixSponsorSection(
    onOpenDialog: () -> Unit,
    onOpenList: () -> Unit
) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp),
        insideMargin = PaddingValues(0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MiuixCardClickable(
                icon = Icons.Outlined.Favorite,
                title = "请作者喝咖啡",
                summary = "点击查看赞助码",
                onClick = onOpenDialog
            )
            MiuixCardClickable(
                icon = Icons.Outlined.People,
                title = "赞助列表",
                summary = "感谢所有支持者",
                onClick = onOpenList
            )
        }
    }
}