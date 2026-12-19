package mio.lock.kill.ui.md3.page.log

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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.md3.page.log.component.LogEmptyState
import mio.lock.kill.ui.md3.page.log.component.LogItem

/**
 * 日志界面（无 Scaffold / 无 TopAppBar，用于嵌套在设置弹窗里）。
 */
@Composable
fun LogScreen(
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val logs by AppLogger.logs.collectAsStateWithLifecycle()
    val isRecording by AppLogger.isRecording.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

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

    Column(modifier = modifier.fillMaxSize()) {

        // ========== 顶部操作栏 ==========
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(
                        if (selectionMode) "已选 ${selectedIds.size} 条" else "运行日志",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${logs.size} 条记录 · ${if (isRecording) "记录中" else "已暂停"}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (selectionMode) {
                    IconButton(
                        onClick = { selectionMode = false },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.Close, "退出多选", modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = {
                            copyEntries(context, logs.filter { it.id in selectedIds })
                            selectionMode = false
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, "复制选中", modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { selectedIds.clear() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.Deselect, "取消全选", modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = {
                            selectedIds.clear()
                            selectedIds.addAll(logs.map { it.id })
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.SelectAll, "全选", modifier = Modifier.size(20.dp))
                    }
                } else {
                    IconButton(
                        onClick = { AppLogger.toggleRecording() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            if (isRecording) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle,
                            if (isRecording) "暂停记录" else "开始记录",
                            modifier = Modifier.size(20.dp),
                            tint = if (isRecording)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { copyAll(context) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, "复制全部", modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { shareAll(context) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.Share, "分享", modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { AppLogger.clear() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.DeleteSweep, "清空", modifier = Modifier.size(20.dp))
                    }

                    // ★★★ 右上角关闭叉 ★★★
                    if (onClose != null) {
                        Spacer(Modifier.width(4.dp))
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                "关闭",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        // ========== 列表 / 空状态 ==========
        Box(modifier = Modifier.fillMaxSize()) {
            if (logs.isEmpty()) {
                LogEmptyState()
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(
                        items = logs,
                        key = { it.id }
                    ) { entry ->
                        LogItem(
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
    }
}