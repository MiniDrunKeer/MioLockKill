package mio.lock.kill.ui.miuix.page.scan.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixScanModeChooser(
    enabled: Boolean,
    onFullScan: () -> Unit,
    onAiAnalyze: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = onFullScan,
            enabled = enabled,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            minWidth = 0.dp,
            colors = ButtonDefaults.buttonColors(
                color = colorScheme.primary,
                contentColor = colorScheme.onPrimary
            )
        ) {
            Text("全盘扫描")
        }

        Button(
            onClick = onAiAnalyze,
            enabled = true,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            minWidth = 0.dp,
            colors = ButtonDefaults.buttonColors(
                color = colorScheme.secondaryContainer,
                contentColor = colorScheme.onSurface
            )
        ) {
            Text("AI 分析")
        }
    }
}