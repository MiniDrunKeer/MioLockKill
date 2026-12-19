package mio.lock.kill.ui.md3.page.kernel

import android.content.Context
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.kpm.KpmDirs
import mio.lock.kill.ui.common.viewmodel.kpm.KpmUiState
import mio.lock.kill.ui.common.viewmodel.kpm.KpmViewModel
import mio.lock.kill.ui.common.viewmodel.kpm.SetupStage

/**
 * 加载向导。
 *
 * 设计目标是"用户只点一个按钮"：
 * 自动识别本机 Root 管理器并用它的命令行装 KPatch-Next，
 * 全程把 kpatch / ksud / magisk 的输出像终端一样滚在下方。
 * 装不上才退回到"复制 zip 让用户手动刷入"，并给出手动步骤。
 */
@Composable
internal fun SetupDialog(state: KpmUiState, vm: KpmViewModel, context: Context) {
    if (!state.showSetupDialog) return

    AlertDialog(
        onDismissRequest = {
            if (state.setupStage != SetupStage.INSTALLING) vm.closeSetupDialog()
        },
        icon = {
            Icon(
                when (state.setupStage) {
                    SetupStage.DONE -> Icons.Default.CheckCircle
                    SetupStage.FAILED, SetupStage.MANUAL_REQUIRED -> Icons.Default.Error
                    else -> Icons.Default.Memory
                },
                null,
                tint = when (state.setupStage) {
                    SetupStage.DONE -> MaterialTheme.colorScheme.primary
                    SetupStage.FAILED, SetupStage.MANUAL_REQUIRED -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.primary
                }
            )
        },
        title = {
            Text(
                when (state.setupStage) {
                    SetupStage.DETECTING -> "正在检测环境"
                    SetupStage.CONFIRM -> "加载内核模块"
                    SetupStage.INSTALLING -> "正在安装并加载"
                    SetupStage.DONE -> "加载完成"
                    SetupStage.MANUAL_REQUIRED -> "需要手动安装"
                    SetupStage.FAILED -> "加载失败"
                    SetupStage.IDLE -> "加载内核模块"
                }
            )
        },
        text = {
            Column(
                Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (state.setupStage) {
                    SetupStage.DETECTING -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("检查 Root、KPatch-Next 与 Root 管理器…")
                        }
                    }

                    SetupStage.CONFIRM -> ConfirmContent(state, vm, context)

                    SetupStage.INSTALLING -> {
                        Text(
                            "安装过程会输出到下面的控制台，请勿退出此页面。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ConsoleView(state.consoleLines)
                    }

                    SetupStage.DONE -> {
                        Icon(
                            Icons.Default.CheckCircle, null,
                            Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(state.setupMessage.ifBlank { "MioKPM 已加载" })
                        ConsoleView(state.consoleLines, maxHeight = 220)
                    }

                    SetupStage.MANUAL_REQUIRED, SetupStage.FAILED -> {
                        Text(
                            state.setupMessage,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (state.consoleLines.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text("安装输出", style = MaterialTheme.typography.labelMedium)
                            ConsoleView(state.consoleLines, maxHeight = 220)
                        }
                    }

                    SetupStage.IDLE -> Unit
                }
            }
        },
        confirmButton = {
            when (state.setupStage) {
                SetupStage.CONFIRM -> {
                    Button(
                        onClick = { vm.installAndLoad(context) },
                        enabled = state.kPatchInstalled || state.managers.isNotEmpty()
                    ) {
                        Text(
                            when {
                                state.kPatchInstalled -> "一键加载"
                                state.managers.isNotEmpty() -> "安装并加载"
                                else -> "无法自动安装"
                            }
                        )
                    }
                }
                SetupStage.DONE -> {
                    TextButton(onClick = { vm.closeSetupDialog() }) { Text("完成") }
                }
                SetupStage.MANUAL_REQUIRED, SetupStage.FAILED -> {
                    TextButton(onClick = { vm.openSetupDialog() }) { Text("重新检测") }
                }
                SetupStage.INSTALLING -> Unit
                else -> TextButton(onClick = { vm.closeSetupDialog() }) { Text("关闭") }
            }
        },
        dismissButton = when (state.setupStage) {
            SetupStage.CONFIRM -> {
                { TextButton(onClick = { vm.closeSetupDialog() }) { Text("取消") } }
            }
            SetupStage.MANUAL_REQUIRED, SetupStage.FAILED -> {
                { TextButton(onClick = { vm.closeSetupDialog() }) { Text("关闭") } }
            }
            else -> null
        }
    )
}

@Composable
private fun ConfirmContent(state: KpmUiState, vm: KpmViewModel, context: Context) {
    // 第 1 步：KPatch-Next 环境
    StepRow(
        index = "1",
        title = "KPatch-Next 环境",
        ok = state.kPatchInstalled,
        lines = listOf(
            when {
                state.kPatchInstalled -> "已就绪，跳过安装"
                state.kPatchModuleInstalled -> "模块已安装，但 kpatch 暂不可执行（可能还没重启）"
                state.managers.isNotEmpty() -> "未安装，将用${state.managers.joinToString(" / ") { it.displayName }}自动安装"
                else -> "未安装，且没有检测到可用的 Root 管理器"
            }
        )
    )

    // 第 2 步：Root 管理器信息（可展开查看）
    if (state.managers.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Info, null, Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "检测到 Root 管理器：${state.managers.joinToString("、") { it.displayName }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    HorizontalDivider()

    // 第 3 步：MioKPM
    StepRow(
        index = "2",
        title = "加载 MioKPM 内核模块",
        ok = state.kPatchInstalled,
        lines = listOf(
            if (state.kPatchInstalled) "将释放内置模块并加载（已加载会先自动卸载）"
            else "需要先完成第 1 步"
        )
    )

    if (!state.kPatchInstalled && state.managers.isEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Warning, null, Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "没有找到可自动调用的 Root 管理器",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
                Text(
                    "点击下方按钮会把 KPatch-Next 模块包保存到\n${KpmDirs.FALLBACK_SAVE_DIR}\n" +
                        "然后你在自己的 Root 管理器里手动刷入，重启后再回来加载。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
private fun StepRow(index: String, title: String, ok: Boolean, lines: List<String>) {
    Row(verticalAlignment = Alignment.Top) {
        Surface(
            color = if (ok) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(50),
            modifier = Modifier.size(24.dp)
        ) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    index,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (ok) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Icon(
                    if (ok) Icons.Default.CheckCircle else Icons.Default.Error, null,
                    Modifier.size(14.dp),
                    tint = if (ok) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error
                )
            }
            lines.forEach {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 终端风格输出框。
 * 自动跟随最新一行，让用户能看见安装进度而不是一个静态转圈。
 */
@Composable
private fun ConsoleView(lines: List<String>, maxHeight: Int = 320) {
    if (lines.isEmpty()) return
    val listState = rememberLazyListState()
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .heightIn(max = maxHeight.dp)
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            itemsIndexed(lines) { _, line ->
                Text(
                    text = line.ifEmpty { " " },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = when {
                        line.startsWith("✓") || line.startsWith("▶") ->
                            MaterialTheme.colorScheme.primary
                        line.startsWith("✗") || line.startsWith("⚠") ->
                            MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }
    }
}
