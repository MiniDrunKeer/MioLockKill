package mio.lock.kill.ui.md3.page.scan.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 扫描模式选择：
 *  - 全盘扫描
 *  - AI 分析 APK（开发中）
 */
@Composable
fun ScanModeChooser(
    enabled: Boolean,
    onFullScan: () -> Unit,
    onAiAnalyze: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = onFullScan,
            enabled = enabled,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        ) {
            Icon(Icons.Filled.Search, contentDescription = null)
            Text(" 全盘扫描")
        }

        OutlinedButton(
            onClick = onAiAnalyze,
            enabled = true,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
            Text(" AI 分析")
        }
    }
}