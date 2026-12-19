package mio.lock.kill.ui.md3.page.setting.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.setting.TriggerAction
import mio.lock.kill.ui.common.viewmodel.setting.TriggerConfig
import mio.lock.kill.ui.common.viewmodel.setting.TriggerMode

@Composable
fun TriggerConfigDialogM3(
    title: String,
    initial: TriggerConfig,
    isFull: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (TriggerConfig) -> Unit
) {
    var modes by remember { mutableStateOf(initial.modes) }
    var clickCount by remember { mutableIntStateOf(initial.clickCount.coerceIn(1, 10)) }
    var shakeStrength by remember { mutableFloatStateOf(initial.shakeStrength.coerceIn(1f, 10f)) }
    var actions by remember { mutableStateOf(initial.actions.toSet()) }

    val hasShake = modes.contains(TriggerMode.SHAKE)
    val hasAnyVolume = modes.contains(TriggerMode.ANY_VOLUME)
    val hasUpDown = modes.contains(TriggerMode.VOLUME_UP) || modes.contains(TriggerMode.VOLUME_DOWN)
    val hasVolume = hasAnyVolume || hasUpDown

    fun toggleMode(m: TriggerMode) {
        val newModes = modes.toMutableSet()
        when (m) {
            TriggerMode.ANY_VOLUME -> {
                if (newModes.contains(m)) newModes.remove(m)
                else {
                    newModes.remove(TriggerMode.VOLUME_UP)
                    newModes.remove(TriggerMode.VOLUME_DOWN)
                    newModes.add(m)
                }
            }
            TriggerMode.VOLUME_UP, TriggerMode.VOLUME_DOWN -> {
                if (newModes.contains(m)) newModes.remove(m)
                else {
                    newModes.remove(TriggerMode.ANY_VOLUME)
                    newModes.add(m)
                }
            }
            else -> {
                if (newModes.contains(m)) newModes.remove(m) else newModes.add(m)
            }
        }
        modes = newModes
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // ---- 触发按键（多选） ----
                Text("触发按键（可多选）", fontWeight = FontWeight.SemiBold)
                TriggerMode.entries.forEach { m ->
                    val selected = modes.contains(m)
                    val disabled = (m == TriggerMode.VOLUME_UP || m == TriggerMode.VOLUME_DOWN) && hasAnyVolume
                            || (m == TriggerMode.ANY_VOLUME && hasUpDown)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !disabled) { toggleMode(m) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = { if (!disabled) toggleMode(m) },
                            enabled = !disabled
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(m.label)
                            if (m == TriggerMode.ANY_VOLUME) {
                                Text(
                                    "包含音量加与音量减",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                // ---- 点击次数（仅当有音量键时）----
                if (hasVolume) {
                    Text("点击次数（仅对音量键生效）", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Slider(
                            value = clickCount.toFloat(),
                            onValueChange = { clickCount = it.toInt().coerceIn(1, 10) },
                            valueRange = 1f..10f, steps = 8,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("$clickCount")
                    }
                }

                // ---- 摇晃力度（仅当有摇晃时）----
                if (hasShake) {
                    Text("摇晃力度（摇一次即可触发）", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Slider(
                            value = shakeStrength,
                            onValueChange = { shakeStrength = it },
                            valueRange = 1f..10f, steps = 8,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("${shakeStrength.toInt()}")
                    }
                    Text(
                        "数值越大越不灵敏（需要更用力摇晃），摇一次即可触发",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider()

                // ---- 触发事件 ----
                Text("触发事件（可多选搭配）", fontWeight = FontWeight.SemiBold)
                TriggerAction.entries.forEach { action ->
                    val isChecked = action in actions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                actions = if (isChecked) actions - action else actions + action
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { c ->
                                actions = if (c) actions + action else actions - action
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(action.label)
                            Text(
                                action.desc,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (modes.isEmpty()) return@TextButton
                val finalActions = actions.ifEmpty { setOf(TriggerAction.DISABLE) }
                onConfirm(
                    TriggerConfig(
                        modes = modes,
                        clickCount = clickCount,
                        shakeStrength = shakeStrength,
                        actions = finalActions.toList()
                    ).normalized()
                )
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}