package mio.lock.kill.ui.miuix.page.setting.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.setting.TriggerAction
import mio.lock.kill.ui.common.viewmodel.setting.TriggerConfig
import mio.lock.kill.ui.common.viewmodel.setting.TriggerMode
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixTriggerConfigDialog(
    title: String,
    initial: TriggerConfig,
    isFull: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (TriggerConfig) -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme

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

    WindowDialog(
        show = true,
        title = title,
        summary = if (isFull) "全面模式的强力拦截配置" else "普通拦截配置",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ---- 触发按键（多选） ----
            Text(
                "触发按键（可多选）",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TriggerMode.entries.forEach { m ->
                    val selected = modes.contains(m)
                    val disabled = (m == TriggerMode.VOLUME_UP || m == TriggerMode.VOLUME_DOWN) && hasAnyVolume
                            || (m == TriggerMode.ANY_VOLUME && hasUpDown)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !disabled) { toggleMode(m) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            state = if (selected) ToggleableState.On else ToggleableState.Off,
                            onClick = { if (!disabled) toggleMode(m) },
                            enabled = !disabled
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                m.label,
                                fontSize = 15.sp,
                                color = if (disabled) colorScheme.onSurface.copy(alpha = 0.4f)
                                        else colorScheme.onSurface
                            )
                            if (m == TriggerMode.ANY_VOLUME) {
                                Text(
                                    "包含音量加与音量减",
                                    fontSize = 12.sp,
                                    color = colorScheme.onSurface.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // ---- 点击次数（仅当有音量键时） ----
            if (hasVolume) {
                Text(
                    "点击次数（仅对音量键生效）",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Slider(
                        value = clickCount.toFloat(),
                        onValueChange = { clickCount = it.toInt().coerceIn(1, 10) },
                        valueRange = 1f..10f,
                        steps = 8,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "$clickCount 次",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary
                    )
                }
            }

            // ---- 摇晃力度（仅当有摇晃时） ----
            if (hasShake) {
                Text(
                    "摇晃力度（摇一次即可触发）",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Slider(
                        value = shakeStrength,
                        onValueChange = { shakeStrength = it },
                        valueRange = 1f..10f,
                        steps = 8,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "${shakeStrength.toInt()}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary
                    )
                }
                Text(
                    "数值越大越不灵敏（需要更用力摇晃），摇一次即可触发",
                    fontSize = 12.sp,
                    color = colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }

            HorizontalDivider()

            // ---- 触发事件 ----
            Text(
                "触发事件（可多选搭配）",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TriggerAction.entries.forEach { action ->
                    val isChecked = action in actions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                actions = if (isChecked) actions - action else actions + action
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            state = if (isChecked) ToggleableState.On else ToggleableState.Off,
                            onClick = {
                                actions = if (isChecked) actions - action else actions + action
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(action.label, fontSize = 15.sp, color = colorScheme.onSurface)
                            Text(
                                action.desc,
                                fontSize = 12.sp,
                                color = colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }

            // ---- 底部按钮 ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    minWidth = 0.dp
                )
                Button(
                    onClick = {
                        if (modes.isEmpty()) return@Button
                        val finalActions = actions.ifEmpty { setOf(TriggerAction.DISABLE) }
                        val cfg = TriggerConfig(
                            modes = modes,
                            clickCount = clickCount,
                            shakeStrength = shakeStrength,
                            actions = finalActions.toList()
                        ).normalized()
                        onConfirm(cfg)
                    },
                    modifier = Modifier.weight(1f),
                    minWidth = 0.dp,
                    colors = ButtonDefaults.buttonColors(
                        color = colorScheme.primary,
                        contentColor = colorScheme.onPrimary
                    )
                ) { Text("保存") }
            }
        }
    }
}