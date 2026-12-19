package mio.lock.kill.ui.miuix.page.setting.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mio.lock.kill.ui.common.viewmodel.setting.TriggerConfig
import top.yukonga.miuix.kmp.basic.Card

@Composable
fun MiuixTriggerSection(
    normalTrigger: TriggerConfig,
    fullTrigger: TriggerConfig,
    onEditNormal: () -> Unit,
    onEditFull: () -> Unit
) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp),
        insideMargin = PaddingValues(0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MiuixCardClickable(
                icon = Icons.Outlined.TouchApp,
                title = "普通模式触发方式",
                summary = normalTrigger.summary(),
                onClick = onEditNormal
            )
            MiuixCardClickable(
                icon = Icons.Outlined.Security,
                title = "全面模式触发方式",
                summary = fullTrigger.summary(),
                onClick = onEditFull
            )
        }
    }
}