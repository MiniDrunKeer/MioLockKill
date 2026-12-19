package mio.lock.kill.ui.miuix.page.setting.component

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.ui.common.effect.BlockEffectRegistry
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Switch

@Composable
fun MiuixProtectionSection(
    showEffectPicker: Boolean,
    onEffectPickerChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)
    }

    var redirectAfterBlock by remember {
        mutableStateOf(prefs.getBoolean("redirect_after_block", true))
    }
    var showBlockEffect by remember {
        mutableStateOf(prefs.getBoolean("show_block_effect", true))
    }
    var blockVolume by remember {
        mutableStateOf(prefs.getBoolean("block_volume", true))
    }
    var keyVibrateFeedback by remember {
        mutableStateOf(prefs.getBoolean("key_vibrate_feedback", false))
    }

    var currentEffectName by remember { mutableStateOf("未选择") }
    LaunchedEffect(showEffectPicker, showBlockEffect) {
        currentEffectName = runCatching {
            val id = BlockEffectRegistry.getSelectedId(context)
            BlockEffectRegistry.findById(context, id)?.displayName ?: "未选择"
        }.getOrDefault("未选择")
    }

    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp),
        insideMargin = PaddingValues(0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MiuixSwitchRow(
                icon = Icons.Outlined.Undo,
                title = "拦截后跳转界面",
                checked = redirectAfterBlock,
                onCheckedChange = {
                    redirectAfterBlock = it
                    prefs.edit().putBoolean("redirect_after_block", it).apply()
                }
            )

            MiuixCardClickable(
                icon = Icons.Outlined.AutoAwesome,
                title = "拦截特效",
                summary = if (showBlockEffect) "当前：$currentEffectName" else "已关闭",
                onClick = {
                    if (showBlockEffect) onEffectPickerChange(true)
                },
                trailing = {
                    Switch(
                        checked = showBlockEffect,
                        onCheckedChange = {
                            showBlockEffect = it
                            prefs.edit().putBoolean("show_block_effect", it).apply()
                            MyAccessibilityService.getInstance()?.setShowBlockEffect(it)
                        }
                    )
                }
            )

            MiuixSwitchRow(
                icon = Icons.Outlined.VolumeOff,
                title = "阻止音量调节",
                description = "重启防护后生效",
                checked = blockVolume,
                onCheckedChange = {
                    blockVolume = it
                    prefs.edit().putBoolean("block_volume", it).apply()
                    MyAccessibilityService.getInstance()?.setBlockVolume(it)
                }
            )

            MiuixSwitchRow(
                icon = Icons.Outlined.Vibration,
                title = "按键震动反馈",
                description = "按可触发事件的音量键时震动一下",
                checked = keyVibrateFeedback,
                onCheckedChange = {
                    keyVibrateFeedback = it
                    prefs.edit().putBoolean("key_vibrate_feedback", it).apply()
                    MyAccessibilityService.getInstance()?.setKeyVibrateFeedback(it)
                }
            )
        }
    }
}