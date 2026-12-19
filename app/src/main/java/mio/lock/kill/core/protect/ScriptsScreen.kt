package mio.lock.kill.core.protect

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.ui.common.toast.MioToasterHolder

/**
 * 保活脚本管理页。
 *
 * 列出本 App 所有后台脚本，显示运行状态和 PID，
 * 支持单个停止和批量全部停止。
 *
 * 停止顺序在 [ProtectScripts] 里处理（先断看门狗再断目标），
 * 这里只负责展示和触发。
 */
@Composable
fun ScriptsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    var list by remember { mutableStateOf<List<ProtectScripts.ScriptInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var working by remember { mutableStateOf(false) }
    var showStopAll by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            loading = true
            val s = withContext(Dispatchers.IO) {
                runCatching { ProtectScripts.scan(context) }.getOrDefault(emptyList())
            }
            list = s
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    val runningCount = list.count { it.running }

    Column(Modifier.fillMaxSize()) {
        // ---- 顶栏 ----
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) { Text("返回") }
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text("后台脚本", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                    Text(
                        "运行中 $runningCount / 共 ${list.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { refresh() }, enabled = !loading) {
                    Icon(Icons.Filled.Refresh, contentDescription = "刷新")
                }
            }
        }

        // ---- 批量操作 ----
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.DeleteSweep, contentDescription = null,
                    tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("全部停止", style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold)
                    Text(
                        "按「看门狗 → 各脚本」顺序停止，防止被拉起",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showStopAll = true },
                    enabled = !working && runningCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text("停止", fontWeight = FontWeight.Bold)
                }
            }
        }

        // ---- 列表 ----
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("正在扫描脚本…", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp, end = 16.dp, bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (list.isEmpty()) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(40.dp),
                            contentAlignment = Alignment.Center) {
                            Text(
                                "没有发现任何后台脚本",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(list, key = { it.path }) { info ->
                    ScriptCard(
                        info = info,
                        working = working,
                        onStop = {
                            scope.launch {
                                working = true
                                val ok = withContext(Dispatchers.IO) {
                                    runCatching {
                                        ProtectScripts.stop(context, info)
                                    }.getOrDefault(false)
                                }
                                working = false
                                MioToasterHolder.info(
                                    if (ok) "${info.name} 已停止" else "停止失败，请检查权限"
                                )
                                refresh()
                            }
                        }
                    )
                }
            }
        }
    }

    if (showStopAll) {
        AlertDialog(
            onDismissRequest = { showStopAll = false },
            title = { Text("停止全部脚本？") },
            text = {
                Text(
                    "将停止看门狗、无障碍压制、救援监听、隔离区压制，\n" +
                        "并清理历史遗留脚本。\n\n" +
                        "停止后防护功能失效，需要重新开启才会恢复。"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showStopAll = false
                        scope.launch {
                            working = true
                            val n = withContext(Dispatchers.IO) {
                                runCatching { ProtectScripts.stopAll(context) }
                                    .getOrDefault(0)
                            }
                            working = false
                            MioToasterHolder.success("已停止 $n 个脚本")
                            refresh()
                        }
                    }
                ) { Text("全部停止", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showStopAll = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ScriptCard(
    info: ProtectScripts.ScriptInfo,
    working: Boolean,
    onStop: () -> Unit
) {
    val running = info.running
    val danger = info.role == ProtectScripts.Role.LEGACY

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (danger) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 状态点
                Box(
                    Modifier.size(9.dp).clip(CircleShape).background(
                        if (running) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    )
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    info.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (danger) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (running) {
                    Text(
                        "运行中",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        "已停止",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Text(
                info.path,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = if (danger) MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.75f)
                else MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (running && info.pids.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "PID: " + info.pids.joinToString(", "),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (info.revivedBy != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "会被 ${info.revivedBy} 自动拉起，停止时需先停看门狗",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (running) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onStop,
                    enabled = !working,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(38.dp)
                ) {
                    Icon(Icons.Outlined.Stop, contentDescription = null,
                        modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("停止", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
