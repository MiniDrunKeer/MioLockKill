package mio.lock.kill.core.protect

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import kotlin.math.roundToInt

/**
 * 手动救援的设置面板。
 *
 * 点保护页"手动救援"卡片弹出这个，可调：
 *  - 连按次数（2–10）
 *  - 按键方向（上 / 下 / 任意）
 *  - 连按窗口（1–5 秒）
 *  - 触发冷却（3–60 秒）
 *
 * 改完立即写入并重启监听脚本，让新参数生效。
 */
@Composable
fun RescueSettingsPanel(
    context: Context,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()

    var needed by remember { mutableIntStateOf(RescueSettings.neededClicks(context)) }
    var mode by remember { mutableStateOf(RescueSettings.keyMode(context)) }
    var gap by remember { mutableIntStateOf(RescueSettings.gapSeconds(context)) }
    var cooldown by remember { mutableIntStateOf(RescueSettings.cooldownSeconds(context)) }
    var autoSec by remember { mutableIntStateOf(RescueSettings.autoActionSeconds(context)) }

    fun persist() {
        RescueSettings.setNeededClicks(context, needed)
        RescueSettings.setKeyMode(context, mode)
        RescueSettings.setGapSeconds(context, gap)
        RescueSettings.setCooldownSeconds(context, cooldown)
        RescueSettings.setAutoActionSeconds(context, autoSec)
        scope.launch(Dispatchers.IO) {
            ProtectRescue.reconfigure(context)
        }
        Toast.makeText(context, "已保存，救援监听已重启", Toast.LENGTH_SHORT).show()
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(Modifier.padding(24.dp)) {

            Text(
                "手动救援设置",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "按指定方式连按音量键，立刻中断可疑应用并弹出处置面板",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(20.dp))

            // ---------- 按键方向 ----------
            SectionTitle("按键方向")
            Spacer(Modifier.height(8.dp))
            RescueSettings.KeyMode.entries.forEach { m ->
                val selected = mode == m
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { mode = m }
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (m) {
                            RescueSettings.KeyMode.UP -> Icons.Outlined.KeyboardArrowUp
                            RescueSettings.KeyMode.DOWN -> Icons.Outlined.KeyboardArrowDown
                            RescueSettings.KeyMode.ANY -> Icons.Outlined.SwapVert
                        },
                        contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            m.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            m.hint,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected)
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(12.dp))

            // ---------- 连按次数 ----------
            StepperRow(
                title = "连按次数",
                value = needed,
                unit = "次",
                min = 2,
                max = 10,
                onChange = { needed = it }
            )

            Spacer(Modifier.height(8.dp))

            // ---------- 连按窗口 ----------
            StepperRow(
                title = "连按窗口",
                value = gap,
                unit = "秒内有效",
                min = 1,
                max = 5,
                onChange = { gap = it }
            )

            Spacer(Modifier.height(8.dp))

            // ---------- 冷却 ----------
            StepperRow(
                title = "触发冷却",
                value = cooldown,
                unit = "秒",
                min = 3,
                max = 60,
                step = 1,
                onChange = { cooldown = it }
            )

            Spacer(Modifier.height(8.dp))

            // ---------- 面板自动处置时间 ----------
            StepperRow(
                title = "面板自动处置",
                value = autoSec,
                unit = "秒后自动隔离",
                min = 5,
                max = 120,
                step = 5,
                onChange = { autoSec = it }
            )


            Spacer(Modifier.height(16.dp))

            // ---------- 效果预览 ----------
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.TouchApp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "${mode.label}连按 $needed 次（${gap} 秒内），冷却 ${cooldown} 秒，面板 $autoSec 秒后自动处置",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = {
                        persist()
                        onDismiss()
                    }
                ) {
                    Text("保存并重启", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun StepperRow(
    title: String,
    value: Int,
    unit: String,
    min: Int,
    max: Int,
    step: Int = 1,
    onChange: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                "$value $unit",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(8.dp))
            StepButton("−", enabled = value > min) { onChange((value - step).coerceAtLeast(min)) }
            Spacer(Modifier.width(6.dp))
            StepButton("+", enabled = value < max) { onChange((value + step).coerceAtMost(max)) }
        }
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(
                if (enabled) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
    }
}
