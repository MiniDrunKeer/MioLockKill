package mio.lock.kill.ui.miuix.page.whitelist.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MiuixWhitelistEmptyState() {
    Text(
        "暂无白名单应用\n点击右上角 + 添加",
        fontSize = 14.sp,
        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.5f),
        textAlign = TextAlign.Center
    )
}