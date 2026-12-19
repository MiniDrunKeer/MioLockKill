package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
fun MiuixModeSelectorCard(
    currentMode: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = when (currentMode) {
        1 -> "全面模式"
        2 -> "自动模式"
        else -> "普通模式"
    }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clickable { onClick() },
        colors = CardDefaults.defaultColors(color = colorScheme.surfaceContainerHighest),
        pressFeedbackType = PressFeedbackType.Tilt,
        insideMargin = PaddingValues(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("当前模式", fontSize = 13.sp, color = colorScheme.onSurface.copy(alpha = 0.6f))
                Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colorScheme.onSurface)
            }
            Text("点击切换", fontSize = 13.sp, color = colorScheme.primary)
        }
    }
}
