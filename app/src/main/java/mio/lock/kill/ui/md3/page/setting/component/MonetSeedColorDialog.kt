package mio.lock.kill.ui.md3.page.setting.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val MonetSeedPalette: List<Pair<String, Color>> = listOf(
    "默认紫" to Color(0xFF6750A4),
    "青蓝" to Color(0xFF0061A4),
    "翠绿" to Color(0xFF006E1C),
    "暖橙" to Color(0xFF8B5000),
    "绯红" to Color(0xFFBA1A1A),
    "玫瑰" to Color(0xFF984061),
    "紫罗兰" to Color(0xFF6D4BA0),
    "石青" to Color(0xFF00696E),
)

@Composable
fun MonetSeedColorDialog(
    currentColor: Color,
    onDismiss: () -> Unit,
    onConfirm: (Color) -> Unit
) {
    var selected by remember { mutableStateOf(currentColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择种子颜色", fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Text(
                    "MD3 会基于此颜色生成整套配色方案",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                val rows = MonetSeedPalette.chunked(4)
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        row.forEach { (name, color) ->
                            SeedColorSwatch(
                                name = name,
                                color = color,
                                selected = selected.toArgb() == color.toArgb(),
                                modifier = Modifier.weight(1f),
                                onClick = { selected = color }
                            )
                        }
                        repeat(4 - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}