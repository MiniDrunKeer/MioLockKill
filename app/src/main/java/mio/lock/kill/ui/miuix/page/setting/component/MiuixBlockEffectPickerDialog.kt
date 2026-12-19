package mio.lock.kill.ui.miuix.page.setting.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.effect.BlockEffect
import mio.lock.kill.ui.common.effect.BlockEffectRegistry
import mio.lock.kill.ui.common.effect.BlockEffectType
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * Miuix 版拦截特效选择弹窗。
 * 点击选择，长按预览（对应 MD3 版 BlockEffectPickerDialog）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiuixBlockEffectPickerDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = MiuixTheme.colorScheme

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

    WindowDialog(
        show = true,
        title = "拦截特效",
        summary = "点击选择，长按预览",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (effects.isEmpty()) {
                Text(
                    "未找到任何特效，请确认 ui/common/effect 包下有实现 BlockEffect 的类",
                    fontSize = 13.sp,
                    color = colorScheme.error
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
                        MiuixEffectItem(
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

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    AppLogger.i("BlockEffectPicker", "点击完成, selectedId=$selectedId")
                    runCatching {
                        effects.firstOrNull { it.id == selectedId }?.dismiss()
                    }
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp,
                colors = ButtonDefaults.buttonColors(
                    color = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                )
            ) { Text("完成") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiuixEffectItem(
    effect: BlockEffect,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        colors = CardDefaults.defaultColors(
            color = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainer
        ),
        insideMargin = PaddingValues(14.dp),
        cornerRadius = 14.dp,
        showIndication = true,
        pressFeedbackType = PressFeedbackType.Tilt
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    effect.displayName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                if (effect.description.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        effect.description,
                        fontSize = 12.sp,
                        color = colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }
            if (isSelected) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "已选择",
                    tint = colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}