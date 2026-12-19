package mio.lock.kill.ui.miuix.page.aianalyze

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.core.aianalyze.AiAnalysisViewModel
import mio.lock.kill.core.aianalyze.AiHistoryEntry
import mio.lock.kill.ui.miuix.page.aianalyze.component.MiuixAiProviderDialog
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MiuixAiAnalyzeHubScreen(
    onBack: () -> Unit,
    onStartPick: () -> Unit,
    onOpenHistory: (AiHistoryEntry) -> Unit,
    onToast: (String) -> Unit,
) {
    val vm: AiAnalysisViewModel = viewModel()
    val history by vm.history.collectAsState()
    val colorScheme = MiuixTheme.colorScheme
    val scrollBehavior = MiuixScrollBehavior()
    var showProviderDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.loadHistory() }

    if (showProviderDialog) {
        MiuixAiProviderDialog(onDismiss = {
            showProviderDialog = false
            onToast("已更新 AI 配置")
        })
    }

    if (showClearConfirm) {
        WindowDialog(
            show = true,
            title = "清空历史记录？",
            onDismissRequest = { showClearConfirm = false }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("所有分析记录将被删除，不可恢复。", fontSize = 14.sp)
                Button(
                    onClick = { vm.clearHistory(); showClearConfirm = false; onToast("已清空") },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                ) { Text("清空") }
                TextButton(
                    text = "取消",
                    onClick = { showClearConfirm = false },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "AI 分析",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = colorScheme.onSurface)
                    }
                },
                actions = {
                    TextButton(text = "AI 设置", onClick = { showProviderDialog = true })
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {

            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                onClick = onStartPick
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(32.dp), tint = colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("开始新的分析", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "选择一个 App，AI 会分析其是否为恶意软件",
                            fontSize = 13.sp,
                            color = colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "历史记录（${history.size}）",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (history.isNotEmpty()) {
                    TextButton(text = "清空", onClick = { showClearConfirm = true })
                }
            }

            if (history.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("还没有分析记录", color = colorScheme.onSurface.copy(alpha = 0.6f))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(history, key = { it.id }) { entry ->
                        MiuixHistoryCard(
                            entry = entry,
                            onClick = { onOpenHistory(entry) },
                            onDelete = { vm.deleteHistory(entry.id) }
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun MiuixHistoryCard(
    entry: AiHistoryEntry,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colorScheme = MiuixTheme.colorScheme
    val dateText = remember(entry.timestamp) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(entry.timestamp))
    }
    val verdictText = when (entry.report.verdict) {
        "malicious" -> "恶意"
        "suspicious" -> "可疑"
        "clean" -> "正常"
        else -> "未知"
    }
    val verdictColor = when (entry.report.verdict) {
        "malicious" -> colorScheme.error
        "suspicious" -> colorScheme.primary
        "clean" -> colorScheme.primary
        else -> colorScheme.onSurface.copy(alpha = 0.6f)
    }

    Card(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(entry.appName, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                    Text(verdictText, fontSize = 12.sp, color = verdictColor, fontWeight = FontWeight.Bold)
                }
                Text(entry.packageName, fontSize = 12.sp, color = colorScheme.onSurface.copy(alpha = 0.6f))
                Text(dateText, fontSize = 12.sp, color = colorScheme.onSurface.copy(alpha = 0.6f))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, "删除", tint = colorScheme.error)
            }
        }
    }
}
