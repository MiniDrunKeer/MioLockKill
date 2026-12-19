package mio.lock.kill.ui.miuix.page.log.component

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.log.LogLevel
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text

@androidx.compose.runtime.Composable
internal fun MiuixLogLevelBadge(level: LogLevel) {
    Surface(
        color = miuixLevelColor(level).copy(alpha = 0.15f),
        contentColor = miuixLevelColor(level),
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            level.tag,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}

internal fun miuixLevelColor(level: LogLevel): Color = when (level) {
    LogLevel.DEBUG -> Color(0xFF9E9E9E)
    LogLevel.INFO -> Color(0xFF2196F3)
    LogLevel.WARN -> Color(0xFFFF9800)
    LogLevel.ERROR -> Color(0xFFF44336)
}