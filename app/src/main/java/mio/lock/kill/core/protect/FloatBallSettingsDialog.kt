package mio.lock.kill.core.protect

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 悬浮球的详细设置。
 *
 * 从「手动救援设置」里点悬浮球卡片进入，包含：
 *   是否吸附边缘 / 图标来源 / 自定义图片 / 球大小 / 是否旋转
 *
 * 改完立刻生效（RescueFloatBall.refresh 重建窗口）。
 */
@Composable
fun FloatBallSettingsDialog(
    context: Context,
    onDismiss: () -> Unit
) {
    var snap by remember { mutableStateOf(RescueSettings.ballSnapEdge(context)) }
    var iconMode by remember { mutableStateOf(RescueSettings.ballIconMode(context)) }
    var iconPath by remember { mutableStateOf(RescueSettings.ballIconPath(context)) }
    var size by remember { mutableIntStateOf(RescueSettings.ballSize(context)) }
    var rotate by remember { mutableStateOf(RescueSettings.ballRotate(context)) }
    var rainbow by remember { mutableStateOf(RescueSettings.ballRainbow(context)) }
    var rainbowSpeed by remember { mutableIntStateOf(RescueSettings.ballRainbowSpeed(context)) }
    var ringWidth by remember { mutableIntStateOf(RescueSettings.ballRingWidth(context)) }
    var ringSoft by remember { mutableIntStateOf(RescueSettings.ballRingSoft(context)) }

    fun persist() {
        RescueSettings.setBallSnapEdge(context, snap)
        RescueSettings.setBallIconMode(context, iconMode)
        RescueSettings.setBallIconPath(context, iconPath)
        RescueSettings.setBallSize(context, size)
        RescueSettings.setBallRotate(context, rotate)
        RescueSettings.setBallRainbow(context, rainbow)
        RescueSettings.setBallRainbowSpeed(context, rainbowSpeed)
        RescueSettings.setBallRingWidth(context, ringWidth)
        RescueSettings.setBallRingSoft(context, ringSoft)
        RescueFloatBall.refresh()
    }

    // 从相册选图：拷进应用私有目录，避免权限撤销后读不到
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val dst = RescueIconStore.importFrom(context, uri)
            if (dst != null) {
                iconPath = dst
                iconMode = RescueSettings.ICON_CUSTOM
                persist()
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            Modifier
                .padding(24.dp)
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
        ) {

            Text("悬浮球设置", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("轻点触发救援（无冷却），可拖动",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            Spacer(Modifier.height(18.dp))

            ToggleRow("吸附边缘", "松手后自动贴到最近的左右边", snap) {
                snap = it; persist()
            }

            Spacer(Modifier.height(8.dp))
            ToggleRow("图标旋转", "缓慢自转，更容易被注意到", rotate) {
                rotate = it; persist()
            }

            Spacer(Modifier.height(8.dp))
            ToggleRow("彩色边缘", "图标外圈一道彩虹，颜色沿圆周流动", rainbow) {
                rainbow = it; persist()
            }

            if (rainbow) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("流动速度", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text("${rainbowSpeed}°/s", style = MaterialTheme.typography.bodySmall)
                }
                Slider(
                    value = rainbowSpeed.toFloat(),
                    onValueChange = { rainbowSpeed = it.roundToInt() },
                    onValueChangeFinished = { persist() },
                    valueRange = 30f..360f
                )

                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("边框宽度", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text("${ringWidth}%", style = MaterialTheme.typography.bodySmall)
                }
                Slider(
                    value = ringWidth.toFloat(),
                    onValueChange = { ringWidth = it.roundToInt() },
                    onValueChangeFinished = { persist() },
                    valueRange = 3f..20f
                )

                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("颜色柔和", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (ringSoft == 0) "浓烈" else if (ringSoft >= 80) "淡雅" else "${ringSoft}%",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Slider(
                    value = ringSoft.toFloat(),
                    onValueChange = { ringSoft = it.roundToInt() },
                    onValueChangeFinished = { persist() },
                    valueRange = 0f..100f
                )
            }

            Spacer(Modifier.height(16.dp))

            Text("图标", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            listOf(
                RescueSettings.ICON_APP to "本应用图标",
                RescueSettings.ICON_CUSTOM to "自定义图片",
                RescueSettings.ICON_TEXT to "文字"
            ).forEach { (id, label) ->
                ChoiceRow(label, iconMode == id) {
                    iconMode = id
                    if (id == RescueSettings.ICON_CUSTOM && iconPath == null) {
                        picker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    } else persist()
                }
                Spacer(Modifier.height(6.dp))
            }

            if (iconMode == RescueSettings.ICON_CUSTOM) {
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = {
                    picker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }) { Text(if (iconPath == null) "选择图片" else "重新选择图片") }
            }

            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("大小", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text("${size}dp", style = MaterialTheme.typography.bodySmall)
            }
            Slider(
                value = size.toFloat(),
                onValueChange = { size = it.roundToInt() },
                onValueChangeFinished = { persist() },
                valueRange = 40f..96f
            )

            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(hint, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface
        )
    }
}
