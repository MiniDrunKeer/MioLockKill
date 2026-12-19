package mio.lock.kill.ui.miuix.page.setting.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mio.lock.kill.ui.common.legal.LegalDoc
import mio.lock.kill.ui.common.legal.LegalDocDialog
import top.yukonga.miuix.kmp.basic.Card

/**
 * Miuix 风格的用户协议 / 隐私政策 / 开源许可入口。
 *
 * 不用 md3 的 [mio.lock.kill.ui.common.legal.LegalEntriesWithDialog]，
 * 那个内部是 Material3 Surface，放在 Miuix 界面里样式不统一。
 */
@Composable
fun MiuixLegalEntries() {
    var current by remember { mutableStateOf<LegalDoc?>(null) }

    Card(
        modifier = Modifier.padding(horizontal = 12.dp),
        insideMargin = PaddingValues(0.dp)
    ) {
        MiuixCardClickable(
            icon = Icons.Outlined.Gavel,
            title = "用户协议",
            summary = "使用本应用前请先阅读",
            onClick = { current = LegalDoc.USER_AGREEMENT }
        )
        MiuixCardClickable(
            icon = Icons.Outlined.PrivacyTip,
            title = "隐私政策",
            summary = "本应用如何处理您的数据",
            onClick = { current = LegalDoc.PRIVACY }
        )
        MiuixCardClickable(
            icon = Icons.Outlined.Workspaces,
            title = "开源许可",
            summary = "Apache-2.0 · MPL-2.0 · MioKPM",
            onClick = { current = LegalDoc.OPEN_SOURCE }
        )
    }

    current?.let { doc ->
        LegalDocDialog(doc = doc, onDismiss = { current = null })
    }
}
