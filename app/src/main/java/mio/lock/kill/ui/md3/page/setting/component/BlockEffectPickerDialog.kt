package mio.lock.kill.ui.md3.page.setting.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.effect.BlockEffectRegistry
import mio.lock.kill.ui.common.effect.BlockEffectType
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 拦截特效选择弹窗
 * - 列出 BlockEffectRegistry 里所有可用特效
 * - 点击选择
 * - 长按预览
 */
@Composable
fun BlockEffectPickerDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    val effects = remember {
        runCatching { BlockEffectRegistry.getAllEffects(context) }
            .onFailure {
                AppLogger.e("BlockEffectPicker", "getAllEffects 失败: ${it.message}")
            }
            .getOrDefault(emptyList())
            .also { list ->
                AppLogger.i("BlockEffectPicker", "发现特效 ${list.size} 个: ${list.map { it.id }}")
            }
    }

    var selectedId by remember {
        mutableStateOf(
            runCatching { BlockEffectRegistry.getSelectedId(context) }
                .getOrDefault("")
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("拦截特效", fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column {
                Text(
                    "点击选择，长按预览",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                if (effects.isEmpty()) {
                    Text(
                        "未找到任何特效，请确认 ui/effect 包下有实现 BlockEffect 的类",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(effects, key = { it.id }) { effect ->
                            val isSelected = effect.id == selectedId
                            EffectItem(
                                effect = effect,
                                isSelected = isSelected,
                                onClick = {
                                    AppLogger.i("BlockEffectPicker", "点击选择: ${effect.id}")
                                    selectedId = effect.id
                                    BlockEffectRegistry.setSelected(context, effect.id)
                                },
                                onLongClick = {
                                    AppLogger.i(
                                        "BlockEffectPicker",
                                        "长按预览: ${effect.displayName} (id=${effect.id})"
                                    )
                                    runCatching {
                                        effect.show(context, BlockEffectType.DELETE, 3000)
                                        AppLogger.i("BlockEffectPicker", "show() 调用完成")
                                    }.onFailure {
                                        AppLogger.e(
                                            "BlockEffectPicker",
                                            "show() 抛异常: ${it.javaClass.simpleName}: ${it.message}"
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    AppLogger.i("BlockEffectPicker", "点击完成, selectedId=$selectedId")
                    runCatching {
                        effects.firstOrNull { it.id == selectedId }?.dismiss()
                    }
                    onDismiss()
                }
            ) { Text("完成") }
        }
    )
}