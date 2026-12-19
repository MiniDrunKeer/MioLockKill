package mio.lock.kill.ui.md3.page.aianalyze

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.core.aianalyze.AiAnalysisViewModel
import mio.lock.kill.core.aianalyze.AiStep
import mio.lock.kill.core.aianalyze.ai.AiReport
import mio.lock.kill.ui.md3.page.aianalyze.component.AiProviderDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAnalyzeScreen(
    packageName: String,
    appLabel: String,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    val vm: AiAnalysisViewModel = viewModel()
    val state by vm.state.collectAsState()
    val clipboard = LocalClipboardManager.current
    var showProviderDialog by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableStateOf(state.sliderValue.toFloat()) }
    var started by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.refreshProvider()
        vm.clearReport()
    }

    if (showProviderDialog) {
        AiProviderDialog(onDismiss = {
            showProviderDialog = false
            vm.refreshProvider()
            onToast("已更新 AI 配置")
        })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI 分析") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { showProviderDialog = true }) {
                        Icon(Icons.Filled.Settings, "AI 设置")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(4.dp))

            // 目标信息
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(appLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "AI：${state.providerName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 步数滑条
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "最大分析步数：${if (sliderValue.toInt() >= 100) "不限" else sliderValue.toInt()}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = sliderValue,
                        onValueChange = {
                            sliderValue = it
                            vm.setSliderValue(it.toInt())
                        },
                        valueRange = 5f..100f,
                        enabled = !state.isAnalyzing,
                        steps = 18
                    )

                    HorizontalDivider(Modifier.padding(vertical = 4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = state.tryDecryptPassword,
                            onCheckedChange = { vm.setTryDecryptPassword(it) },
                            enabled = !state.isAnalyzing
                        )
                        Spacer(Modifier.width(4.dp))
                        Column(Modifier.weight(1f)) {
                            Text("分析时尝试解密密码", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "会额外读密码相关类并解密，消耗更多 token",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 开始按钮（未开始时显示）
            if (!started && !state.isAnalyzing && state.report == null && state.error == null) {
                Button(
                    onClick = {
                        started = true
                        vm.startAnalysis(packageName, appLabel)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text("开始分析", style = MaterialTheme.typography.titleMedium)
                }
            }

            // 进度
            if (state.isAnalyzing) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    )
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "分析中（${state.stepCount} 步${if (state.realMaxSteps == Int.MAX_VALUE) "" else " / ${state.realMaxSteps}"}）",
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (state.realMaxSteps != Int.MAX_VALUE) {
                            LinearProgressIndicator(
                                progress = { state.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            state.currentStep,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { vm.cancel(); started = false }) { Text("取消") }
                    }
                }
            }

            // 错误
            if (state.error != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "错误：${state.error}",
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.height(8.dp))
                        Row {
                            TextButton(onClick = { vm.dismissError() }) { Text("关闭") }
                            TextButton(onClick = {
                                vm.clearReport()
                                started = false
                            }) { Text("重试") }
                        }
                    }
                }
            }

            // AI 操作展开列表
            if (state.steps.isNotEmpty()) {
                StepsCard(state.steps, onCopy = { text ->
                    clipboard.setText(AnnotatedString(text))
                    onToast("已复制")
                })
            }

            // 报告
            if (state.report != null) {
                ReportCard(
                    report = state.report!!,
                    onCopy = { text ->
                        clipboard.setText(AnnotatedString(text))
                        onToast("已复制")
                    }
                )
                Button(
                    onClick = {
                        vm.clearReport()
                        started = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("重新分析")
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StepsCard(steps: List<AiStep>, onCopy: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colorScheme = MaterialTheme.colorScheme

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = colorScheme.surfaceContainerLow
        )
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "AI 操作（${steps.size} 步）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    steps.forEach { step ->
                        StepItem(step, onCopy)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StepItem(step: AiStep, onCopy: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colorScheme.surfaceContainer)
            .combinedClickable(
                onClick = { expanded = !expanded },
                onLongClick = {
                    val text = "#${step.index} ${step.summary}\n\n${step.detail}"
                    onCopy(text)
                }
            )
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "#${step.index}",
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(8.dp))
            Text(
                step.summary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = if (expanded) 20 else 2,
                modifier = Modifier.weight(1f)
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(visible = expanded && step.detail.isNotBlank()) {
            Text(
                step.detail,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .fillMaxWidth()
            )
        }
    }
}

@Composable
fun ReportCard(report: AiReport, onCopy: (String) -> Unit) {
    val colorScheme = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

        val (verdictIcon, verdictText) = verdictInfo(report.verdict)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = when (report.verdict) {
                    "malicious" -> colorScheme.errorContainer
                    "suspicious" -> colorScheme.tertiaryContainer
                    else -> colorScheme.primaryContainer
                }
            )
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        verdictIcon,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        verdictText,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "类型：${typeLabel(report.type)} · 置信度：${confidenceLabel(report.confidence)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (report.suggestion.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(report.suggestion, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (!report.password.isNullOrBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = colorScheme.primary
                )
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = colorScheme.onPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "锁机密码",
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onPrimary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onCopy(report.password!!) }) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                "复制",
                                tint = colorScheme.onPrimary
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        report.password!!,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    if (!report.passwordMethod.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "解法：${report.passwordMethod}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        if (report.evidences.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = colorScheme.surfaceContainerLow
                )
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Security,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "关键证据",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    report.evidences.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Text(
                            "${i + 1}. ${e.className}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.primary
                        )
                        if (e.reason.isNotBlank()) {
                            Text(e.reason, style = MaterialTheme.typography.bodySmall)
                        }
                        if (e.code.isNotBlank()) {
                            Text(
                                e.code,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        if (report.markdown.isNotBlank()) {
            var expanded by remember { mutableStateOf(false) }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = colorScheme.surfaceContainerLow
                )
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expanded = !expanded }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "完整报告",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onCopy(report.markdown) }) {
                            Icon(Icons.Filled.ContentCopy, "复制")
                        }
                        Icon(
                            if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null
                        )
                    }
                    AnimatedVisibility(visible = expanded) {
                        Text(
                            report.markdown,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun verdictInfo(v: String): Pair<ImageVector, String> = when (v) {
    "malicious" -> Icons.Filled.Dangerous to "恶意软件"
    "suspicious" -> Icons.Filled.Warning to "可疑"
    "clean" -> Icons.Filled.CheckCircle to "正常"
    else -> Icons.Filled.HelpOutline to "未知"
}

private fun typeLabel(t: String) = when (t) {
    "locker" -> "锁机病毒"
    "privacy" -> "隐私窃取"
    "billing" -> "恶意扣费"
    "remote" -> "远程控制"
    "clean" -> "正常"
    else -> "其他"
}

private fun confidenceLabel(c: String) = when (c) {
    "high" -> "高"
    "medium" -> "中"
    else -> "低"
}
