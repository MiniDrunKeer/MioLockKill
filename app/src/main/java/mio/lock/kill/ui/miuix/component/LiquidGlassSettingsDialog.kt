package mio.lock.kill.ui.miuix.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.miuix.liquid.LiquidGlassStyle

/**
 * 液态玻璃效果调节面板。
 *
 * 所有参数实时生效（改完直接写回 LocalLiquidGlassStyle 的持有者），
 * 「恢复默认」把全部参数重置为 [LiquidGlassStyle.Default]。
 */
@Composable
fun LiquidGlassSettingsDialog(
    style: LiquidGlassStyle,
    onChange: (LiquidGlassStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    // 默认值作为「是否已改动」的参照
    val default = LiquidGlassStyle.Default

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("液态玻璃效果", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                GlassSlider(
                    label = "边缘折射深度",
                    value = style.refractionHeight,
                    range = 0f..48f,
                    onChange = { onChange(style.copy(refractionHeight = it)) }
                )
                GlassSlider(
                    label = "边缘折射强度",
                    value = style.refractionAmount,
                    range = 0f..48f,
                    onChange = { onChange(style.copy(refractionAmount = it)) }
                )
                GlassSlider(
                    label = "玻璃底色不透明度",
                    value = style.containerAlpha,
                    range = 0f..1f,
                    onChange = { onChange(style.copy(containerAlpha = it)) }
                )
                GlassSlider(
                    label = "背景模糊半径",
                    value = style.blurRadius,
                    range = 0f..20f,
                    onChange = { onChange(style.copy(blurRadius = it)) }
                )
                GlassSlider(
                    label = "指示球折射深度",
                    value = style.indicatorRefractionHeight,
                    range = 0f..30f,
                    onChange = { onChange(style.copy(indicatorRefractionHeight = it)) }
                )
                GlassSlider(
                    label = "指示球折射强度",
                    value = style.indicatorRefractionAmount,
                    range = 0f..30f,
                    onChange = { onChange(style.copy(indicatorRefractionAmount = it)) }
                )

                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "拖动滑块即时生效。当前参数与默认值" +
                            (if (style == default) "一致。" else "不同。"),
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(
                    onClick = { onChange(default) }
                ) {
                    Text("恢复默认", fontSize = 13.sp)
                }
            }
        }
    )
}

@Composable
private fun GlassSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 14.sp)
            Text(
                text = if (value < 1f && value > 0f) {
                    String.format("%.2f", value)
                } else {
                    value.toInt().toString()
                },
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
        )
    }
}
