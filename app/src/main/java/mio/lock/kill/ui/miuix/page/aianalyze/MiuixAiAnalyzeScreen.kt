package mio.lock.kill.ui.miuix.page.aianalyze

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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.core.aianalyze.AiAnalysisViewModel
import mio.lock.kill.core.aianalyze.AiStep
import mio.lock.kill.core.aianalyze.ai.AiReport
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import mio.lock.kill.ui.miuix.page.aianalyze.component.MiuixAiProviderDialog


@Composable
fun MiuixAiAnalyzeScreen(
    packageName: String,
    appLabel: String,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    val vm: AiAnalysisViewModel = viewModel()
    val state by vm.state.collectAsState()
    val clipboard = LocalClipboardManager.current
    val colorScheme = MiuixTheme.colorScheme
    var showProviderDialog by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableStateOf(state.sliderValue.toFloat()) }
    var started by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.refreshProvider()
        vm.clearReport()
    }

    if (showProviderDialog) {
        MiuixAiProviderDialog(onDismiss = {
            showProviderDialog = false
            vm.refreshProvider()
            onToast("已更新 AI 配置")
        })
    }

    val scrollBehavior = MiuixScrollBehavior()

    Scaffold(
        topBar = {
            TopAppBar(
                title = "AI 分析",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    TextButton(
                        text = "AI 设置",
                        onClick = { showProviderDialog = true }
                    )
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

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(appLabel, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(packageName, fontSize = 13.sp, color = colorScheme.onSurface.copy(alpha = 0.6f))
                    Spacer(Modifier.height(8.dp))
                    Text("AI：${state.providerName}", fontSize = 13.sp, color = colorScheme.primary)
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "最大分析步数：${if (sliderValue.toInt() >= 100) "不限" else sliderValue.toInt()}",
                        fontSize = 14.sp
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            state = if (state.tryDecryptPassword) androidx.compose.ui.state.ToggleableState.On
                            else androidx.compose.ui.state.ToggleableState.Off,
                            onClick = { vm.setTryDecryptPassword(!state.tryDecryptPassword) },
                            enabled = !state.isAnalyzing
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("分析时尝试解密密码", fontSize = 14.sp)
                            Text(
                                "会额外读密码相关类并解密，消耗更多 token",
                                fontSize = 12.sp,
                                color = colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }

            if (!started && !state.isAnalyzing && state.report == null && state.error == null) {
                Button(
                    onClick = {
                        started = true
                        vm.startAnalysis(packageName, appLabel)
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    minWidth = 0.dp
                ) {
                    Text("开始分析", fontSize = 16.sp)
                }
            }

            if (state.isAnalyzing) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "分析中（${state.stepCount} 步${if (state.realMaxSteps == Int.MAX_VALUE) "" else " / ${state.realMaxSteps}"}）",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(state.currentStep, fontSize = 13.sp, color = colorScheme.onSurface.copy(alpha = 0.6f))
                        TextButton(text = "取消", onClick = { vm.cancel(); started = false })
                    }
                }
            }

            if (state.error != null) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("错误：${state.error}", fontSize = 14.sp, color = colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(text = "关闭", onClick = { vm.dismissError() })
                            TextButton(text = "重试", onClick = { vm.clearReport(); started = false })
                        }
                    }
                }
            }

            if (state.steps.isNotEmpty()) {
                MiuixStepsCard(state.steps, onCopy = { text ->
                    clipboard.setText(AnnotatedString(text))
                    onToast("已复制")
                })
            }

            if (state.report != null) {
                MiuixReportCardPublic(
                    report = state.report!!,
                    onCopy = { text ->
                        clipboard.setText(AnnotatedString(text))
                        onToast("已复制")
                    }
                )
                Button(
                    onClick = { vm.clearReport(); started = false },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    minWidth = 0.dp
                ) { Text("重新分析") }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun MiuixStepsCard(steps: List<AiStep>, onCopy: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colorScheme = MiuixTheme.colorScheme

    Card(modifier = Modifier.fillMaxWidth()) {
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
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
            AnimatedVisibility(expanded, enter = expandVertically(), exit = shrinkVertically()) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    steps.forEach { step -> MiuixStepItem(step, onCopy) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiuixStepItem(step: AiStep, onCopy: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colorScheme = MiuixTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colorScheme.surfaceContainer)
            .combinedClickable(
                onClick = { expanded = !expanded },
                onLongClick = {
                    onCopy("#${step.index} ${step.summary}\n\n${step.detail}")
                }
            )
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("#${step.index}", fontSize = 12.sp, color = colorScheme.primary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text(
                step.summary,
                fontSize = 13.sp,
                maxLines = if (expanded) 20 else 2,
                modifier = Modifier.weight(1f)
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
        AnimatedVisibility(expanded && step.detail.isNotBlank()) {
            Text(
                step.detail,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 6.dp).fillMaxWidth()
            )
        }
    }
}

@Composable
fun MiuixReportCardPublic(report: AiReport, onCopy: (String) -> Unit) {
    val colorScheme = MiuixTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

        val (verdictIcon, verdictText) = verdictInfo(report.verdict)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        verdictIcon,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = when (report.verdict) {
                            "malicious" -> colorScheme.error
                            "suspicious" -> colorScheme.primary
                            "clean" -> colorScheme.primary
                            else -> colorScheme.onSurface
                        }
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(verdictText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "类型：${typeLabel(report.type)} · 置信度：${confidenceLabel(report.confidence)}",
                    fontSize = 14.sp
                )
                if (report.suggestion.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(report.suggestion, fontSize = 13.sp)
                }
            }
        }

        if (!report.password.isNullOrBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, null, modifier = Modifier.size(24.dp), tint = colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("锁机密码", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onCopy(report.password!!) }) {
                            Icon(Icons.Filled.ContentCopy, "复制", tint = colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        report.password!!,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.primary
                    )
                    if (!report.passwordMethod.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("解法：${report.passwordMethod}", fontSize = 12.sp, color = colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                }
            }
        }

        if (report.evidences.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Security, null, modifier = Modifier.size(20.dp), tint = colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("关键证据", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(8.dp))
                    report.evidences.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Text("${i + 1}. ${e.className}", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colorScheme.primary)
                        if (e.reason.isNotBlank()) Text(e.reason, fontSize = 13.sp)
                        if (e.code.isNotBlank()) {
                            Text(
                                e.code,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier.padding(top = 4.dp).fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        if (report.markdown.isNotBlank()) {
            var expanded by remember { mutableStateOf(false) }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("完整报告", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onCopy(report.markdown) }) {
                            Icon(Icons.Filled.ContentCopy, "复制", tint = colorScheme.primary)
                        }
                        Icon(
                            if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    AnimatedVisibility(expanded) {
                        Text(
                            report.markdown,
                            fontSize = 13.sp,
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
