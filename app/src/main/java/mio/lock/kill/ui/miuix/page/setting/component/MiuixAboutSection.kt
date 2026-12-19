package mio.lock.kill.ui.miuix.page.setting.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mio.lock.kill.ui.common.data.QQGroups

import top.yukonga.miuix.kmp.basic.Card

@Composable
fun MiuixAboutSection(
    onJoinQQ: () -> Unit
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp)
    ) {
        Card(
            insideMargin = PaddingValues(0.dp)
        ) {
            MiuixCardClickable(
                icon = Icons.Filled.Person,
                title = "加入交流群",
                summary = "${QQGroups.ALL.size} 个群可加入",
                onClick = onJoinQQ
            )
        }
        Spacer(Modifier.height(12.dp))
        // 用户协议 / 隐私政策 / 开源许可（Miuix 风格）
        MiuixLegalEntries()
    }
}
