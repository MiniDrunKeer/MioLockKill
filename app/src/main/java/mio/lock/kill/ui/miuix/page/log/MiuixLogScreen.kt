package mio.lock.kill.ui.miuix.page.log

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.miuix.page.log.component.MiuixLogEmptyState
import mio.lock.kill.ui.miuix.page.log.component.MiuixLogItem
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixLogScreen(
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val logs by AppLogger.logs.collectAsStateWithLifecycle()
    val isRecording by AppLogger.isRecording.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val colorScheme = MiuixTheme.colorScheme

    var selectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<Long>() }

    LaunchedEffect(logs.size, isRecording) {
        if (isRecording && logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.lastIndex)
        }
    }
    LaunchedEffect(selectionMode) {
        if (!selectionMode) selectedIds.clear()
    }

    var showClearDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {

            // ========== 顶部操作栏（无 Scaffold） ==========
            Surface(
                color = colorScheme.surfaceContainer,
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectionMode) {
                        IconButton(
                            onClick = { selectionMode = false },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                "退出多选",
                                tint = colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }

                    Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                        Text(
                            if (selectionMode) "已选 ${selectedIds.size} 条" else "运行日志",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface
                        )
                        Text(
                            "${logs.size} 条记录 · ${if (isRecording) "记录中" else "已暂停"}",
                            fontSize = 11.sp,
                            color = colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }

                    if (selectionMode) {
                        IconButton(
                            onClick = {
                                copyEntries(context, logs.filter { it.id in selectedIds })
                                selectionMode = false
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                "复制选中",
                                tint = colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { selectedIds.clear() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.Deselect,
                                "取消全选",
                                tint = colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                selectedIds.clear()
                                selectedIds.addAll(logs.map { it.id })
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.SelectAll,
                                "全选",
                                tint = colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { AppLogger.toggleRecording() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                if (isRecording) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle,
                                if (isRecording) "暂停记录" else "开始记录",
                                tint = if (isRecording) colorScheme.primary
                                else colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { copyAll(context) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                "复制全部",
                                tint = colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { shareAll(context) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.Share,
                                "分享",
                                tint = colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.DeleteSweep,
                                "清空",
                                tint = colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // ★★★ 新增：右上角关闭叉 ★★★
                        if (onClose != null) {
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    "关闭",
                                    tint = colorScheme.onSurface.copy(alpha = 0.6f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // ========== 列表 ==========
            if (logs.isEmpty()) {
                MiuixLogEmptyState()
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(
                        items = logs,
                        key = { it.id }
                    ) { entry ->
                        MiuixLogItem(
                            entry = entry,
                            selected = entry.id in selectedIds,
                            selectionMode = selectionMode,
                            onClick = {
                                if (selectionMode) {
                                    toggleSelection(selectedIds, entry.id)
                                }
                            },
                            onLongClick = {
                                if (!selectionMode) {
                                    selectionMode = true
                                    selectedIds.add(entry.id)
                                } else {
                                    toggleSelection(selectedIds, entry.id)
                                }
                            }
                        )
                    }
                }
            }
        }

        // ========== 暂停浮层 ==========
        AnimatedVisibility(
            visible = !isRecording,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 60.dp)
        ) {
            Surface(
                color = colorScheme.tertiaryContainer,
                contentColor = colorScheme.onTertiaryContainer,
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.PauseCircle, null, modifier = Modifier.size(14.dp))
                    Text("已暂停记录", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }

    if (showClearDialog) {
        WindowDialog(
            show = showClearDialog,
            title = "清空日志",
            summary = "将删除全部 ${logs.size} 条日志，此操作不可撤销。",
            onDismissRequest = { showClearDialog = false }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        AppLogger.clear()
                        showClearDialog = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp,
                    colors = ButtonDefaults.buttonColors(
                        color = colorScheme.error,
                        contentColor = colorScheme.onError
                    )
                ) { Text("清空") }

                TextButton(
                    text = "取消",
                    onClick = { showClearDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                )
            }
        }
    }
}