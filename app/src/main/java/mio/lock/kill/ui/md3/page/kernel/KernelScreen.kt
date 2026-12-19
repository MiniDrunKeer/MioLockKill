package mio.lock.kill.ui.md3.page.kernel

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShieldMoon
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.ui.common.viewmodel.kpm.CustomDirEntry
import mio.lock.kill.ui.md3.page.deviceowner.BootloaderCheck
import mio.lock.kill.ui.md3.page.deviceowner.BootloaderWarningDialog
import mio.lock.kill.ui.common.viewmodel.kpm.InitStep
import mio.lock.kill.ui.common.viewmodel.kpm.KpmDirs
import mio.lock.kill.ui.common.viewmodel.kpm.KpmRepository
import mio.lock.kill.ui.common.viewmodel.kpm.KpmUiState
import mio.lock.kill.ui.common.viewmodel.kpm.KpmVersions
import mio.lock.kill.ui.common.viewmodel.kpm.KpmViewModel
import mio.lock.kill.ui.common.viewmodel.kpm.SetupStage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KernelScreen(modifier: Modifier = Modifier, vm: KpmViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    /*
     * Bootloader 状态闸门。
     *
     * KPM 需要操作内核态，未解锁 BL 时强行加载可能触发 AVB 校验失败导致设备无法启动。
     * 这里在页面加载时先做一次检测：
     *  - 已解锁：正常进入
     *  - 未解锁 / 无法判断：弹出强警告，5 秒后才允许继续，退出不受限
     * 结果按 Context 记忆一次，避免每次重组重复探测。
     */
    var blResult by remember { mutableStateOf<BootloaderCheck.Result?>(null) }
    var blGatePassed by remember { mutableStateOf(false) }
    var blChecked by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val r = BootloaderCheck.check(context)
        blResult = r
        blChecked = true
        // 已确认解锁则直接放行
        if (r.state == BootloaderCheck.State.UNLOCKED) blGatePassed = true
    }

    // 未通过闸门时只显示警告，不渲染后面的界面
    if (!blGatePassed) {
        if (!blChecked) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }
        blResult?.let { r ->
            BootloaderWarningDialog(
                state = r.state,
                evidence = r.evidence,
                onProceed = { blGatePassed = true },
                onExit = { (context as? android.app.Activity)?.finish() }
            )
        }
        return
    }

    LaunchedEffect(Unit) {
        vm.bindContext(context)
        vm.initCheck(context)
    }
    LaunchedEffect(state.toast) {
        state.toast?.let {
            snackbar.showSnackbar(it)
            vm.consumeToast()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { pad ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(horizontal = 16.dp)
        ) {
            if (state.isChecking && state.step == InitStep.CHECK_ROOT) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
                return@Box
            }
            if (!state.hasRoot) {
                NoRootView()
                return@Box
            }
            when (state.step) {
                InitStep.DISCLAIMER -> DisclaimerView { vm.passDisclaimer(context) }
                InitStep.READY -> MainControlView(state, vm)
                else -> Unit
            }
        }
    }

    SetupDialog(state, vm, context)
    VersionDialog(state, vm)
    HookFailuresDialog(state, vm)
    ProtectedDirsDialog(state, vm)
    CustomDirDialog(state, vm)
    DangerPathDialog(state, vm)
    MaskDialog(state, vm)
    RecordsDialog(state, vm)
    CapacityDialog(state, vm)
    AutoStartWarningDialog(state, vm)
    ManagerDialog(state, vm)
    PowerMenuDialog(state, vm)
    UnloadConfirmDialog(state, vm)
    UnloadConsoleDialog(state, vm)
}

// ====================================================================== 未授权

@Composable
private fun NoRootView() {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.Lock, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(16.dp))
        Text("未获取 Root 权限", style = MaterialTheme.typography.titleLarge)
        Text(
            "本功能需要 Root 权限才能管理内核模块",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ====================================================================== 免责声明

@Composable
private fun DisclaimerView(onConfirm: () -> Unit) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    val required = "我已明确以上并承担风险"

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Warning, null, Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "重要免责与协议声明",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(16.dp))

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val c = MaterialTheme.colorScheme.onErrorContainer
                val blocks = listOf(
                    "1. 内核级风险" to
                        "本模块涉及内核级 hook，作者不对任何因使用本模块造成的设备损坏、数据丢失负责。请务必提前备份重要数据。",
                    "2. 兼容性说明" to
                        "本模块仅在测试过的 Android 版本与内核版本下通过测试。其他系统版本/内核如遇问题概不负责。",
                    "3. 临时 Root 警告" to
                        "内核操作无法在临时 Root 环境下运行。您必须具备常驻 Root（Magisk / KernelSU / APatch 等）。",
                    "4. 目录防护警告" to
                        "自定义目录防护是内核级拦截。误把系统目录加入名单会导致设置失效、应用闪退甚至无法开机。App 会拦截已知危险路径，但请务必只保护你自己的数据目录。",
                    "5. 开机自启警告" to
                        "开机自动加载模块未经大量稳定性测试，一旦出现异常可能导致开机循环。建议开机后再手动开启防护。"
                )
                blocks.forEach { (title, body) ->
                    Text(title, fontWeight = FontWeight.Bold, color = c)
                    Text(body, color = c, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("开源许可", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "本内核模块（防格机）以 GPL-3.0 授权，魔改自蓝昼 KPM，核心逻辑未作改动。",
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 21.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "对应源码：",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "https://github.com/MiniDrunKeer/MioKPM",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse("https://github.com/MiniDrunKeer/MioKPM")
                                    )
                                )
                            }
                        }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        mio.lock.kill.ui.common.legal.LegalEntriesWithDialog()

        Spacer(Modifier.height(24.dp))
        Text("请在下方输入框输入指定文字以解锁：")
        Text("\"$required\"", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("在此输入...") },
            singleLine = true
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onConfirm,
            enabled = input.trim() == required,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("我已了解，解锁内核面板")
        }
        Spacer(Modifier.height(32.dp))
    }
}

// ====================================================================== 主面板

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MainControlView(state: KpmUiState, vm: KpmViewModel) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 48.dp, bottom = 24.dp)
    ) {
        // ---------- 顶栏
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "MioKPM",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "内核级目录防护 · KPatch-Next",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { vm.openPowerMenu() }) {
                    Icon(
                        Icons.Default.PowerSettingsNew, "电源菜单",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ---------- 版本条：一句话说清版本状态
        item { VersionBar(state, vm) }

        // ---------- 两个大卡片
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .height(136.dp)
                        .combinedClickable(
                            onClick = {
                                if (state.isLoaded) vm.toggleProtection(!state.protectionOn)
                                else vm.openSetupDialog()
                            },
                            onLongClick = { vm.openProtectedDirsDialog() }
                        ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (state.protectionOn) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    )
                ) {
                    BigCardContent(
                        title = "主防护",
                        value = when {
                            state.protectionOn -> "已开启"
                            state.isLoaded -> "已关闭"
                            else -> "未加载"
                        },
                        hint = when {
                            !state.isLoaded -> "点击加载模块"
                            state.protectionOn -> "点击关闭 · 长按看目录"
                            else -> "点击开启（5 秒后生效）"
                        },
                        icon = if (state.protectionOn) Icons.Default.Shield else Icons.Default.ShieldMoon,
                        active = state.protectionOn
                    )
                }
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .height(136.dp)
                        .clickable { vm.openRecordsDialog() },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    BigCardContent(
                        title = "拦截次数",
                        value = state.blockedCount.toString(),
                        hint = "点击查看明细",
                        icon = Icons.Default.Block,
                        active = false
                    )
                }
            }
        }

        // ---------- 状态告警
        if (state.degraded) {
            item {
                WarningCard(
                    title = "降级模式运行",
                    body = "内核未能安装 unlinkat hook。为防止删除绕过，只读操作也会被拦截，可能影响部分应用的正常使用。",
                    tone = Tone.ERROR
                )
            }
        }
        if (state.hookFailures.isNotEmpty()) {
            item {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.openHooksDialog() },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Warning, null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${state.hookFailures.size} 个 hook 安装失败",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                state.hookFailures.joinToString("、") { it.name },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            "查看",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }
        state.alertComm?.let { comm ->
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Error, null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "检测到对模块目录的写入尝试",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                "进程：$comm",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        TextButton(onClick = { vm.clearAlert() }) {
                            Text("清除", color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }
        }

        // ---------- 目录防护
        item {
            SectionCard("目录防护") {
                SwitchRow(
                    title = "模块目录保护",
                    subtitle = "拦截对 /data/adb 下模块与脚本的写入",
                    checked = state.moduleProtectOn,
                    enabled = state.isLoaded,
                    onCheckedChange = { vm.toggleModuleProtect(it) }
                )
                if (state.moduleBlockCount > 0) {
                    StateRow("模块目录已拦截", "${state.moduleBlockCount} 次")
                }
                HorizontalDivider()
                SwitchRow(
                    title = "自定义目录防护",
                    subtitle = "保护你自己的备份、照片、文档目录",
                    checked = state.customDirEnabled,
                    enabled = state.isLoaded,
                    onCheckedChange = { vm.toggleCustomDir(it) }
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { vm.openCustomDirDialog() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Folder, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("目录规则 ${state.customDirs.size}")
                    }
                    OutlinedButton(
                        onClick = { vm.openMaskDialog() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Tune, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("拦截项 0x${KpmDirs.formatMask(state.mask)}")
                    }
                }
            }
        }

        // ---------- 拦截记录
        item {
            SectionCard("拦截记录") {
                StateRow("记录容量", "${state.recordCapacity} 条")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { vm.openRecordsDialog() },
                        modifier = Modifier.weight(1f)
                    ) { Text("查看记录") }
                    OutlinedButton(
                        onClick = { vm.openCapacityDialog() },
                        modifier = Modifier.weight(1f)
                    ) { Text("调整容量") }
                }
            }
        }

        // ---------- 开机行为（带明确劝退）
        item {
            SectionCard("开机行为") {
                SwitchRow(
                    title = "开机自动加载",
                    subtitle = "重启后自动加载模块并开启防护",
                    checked = state.autoStartEnabled,
                    enabled = true,
                    onCheckedChange = { vm.requestAutoStart(it) }
                )
                WarningCard(
                    title = "建议不要开启",
                    body = "这个功能没有经过大量稳定性测试，也不会在出错时自动取消。如果模块在开机早期加载失败或与系统服务冲突，" +
                        "可能导致无限重启。\n\n建议保持关闭：开机进桌面后手动打开本页面点击开启防护即可。" +
                        "确实需要时，请先确认你能用安全模式或 Recovery 卸载该脚本。",
                    tone = Tone.WARNING,
                    compact = true
                )
            }
        }

        // ---------- 模块操作
        item {
            SectionCard("模块操作") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { vm.refresh() }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("刷新")
                    }
                    OutlinedButton(
                        onClick = { vm.requestUnload() },
                        modifier = Modifier.weight(1f),
                        enabled = state.isLoaded && !state.unloadRunning
                    ) {
                        if (state.unloadRunning) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("卸载中")
                        } else {
                            Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("一键卸载")
                        }
                    }
                }
                StateRow("内核状态", if (state.isLoaded) "运行中" else "未加载")
                StateRow("原始返回", state.statusText.ifBlank { "-" })
                Text(
                    "一键卸载会连续完成解锁与卸载，无需手动计时。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---------- 版本与兼容性
        item {
            SectionCard("版本与兼容性") {
                StateRow("内核版本", state.version.kernelVersion.ifBlank { "读取失败" })
                StateRow("App 内置版本", KpmVersions.BUNDLED_KERNEL_VERSION)
                StateRow(
                    "对比结果",
                    versionStatusText(state.version.status),
                    versionStatusColor(state.version.status)
                )
                if (state.version.needsReload) {
                    OutlinedButton(
                        onClick = { vm.openSetupDialog() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("重新加载模块")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}
// ====================================================================== 通用组件

@Composable
private fun VersionBar(state: KpmUiState, vm: KpmViewModel) {
    val v = state.version
    val container = when (v.status) {
        KpmVersions.VStatus.MATCH -> MaterialTheme.colorScheme.secondaryContainer
        KpmVersions.VStatus.UNSUPPORTED, KpmVersions.VStatus.KERNEL_OLDER ->
            MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val content = when (v.status) {
        KpmVersions.VStatus.MATCH -> MaterialTheme.colorScheme.onSecondaryContainer
        KpmVersions.VStatus.UNSUPPORTED, KpmVersions.VStatus.KERNEL_OLDER ->
            MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    val icon = when (v.status) {
        KpmVersions.VStatus.MATCH -> Icons.Default.CheckCircle
        KpmVersions.VStatus.UNSUPPORTED, KpmVersions.VStatus.KERNEL_OLDER -> Icons.Default.Error
        else -> Icons.Default.Info
    }

    Card(
        Modifier
            .fillMaxWidth()
            .clickable { vm.openVersionDialog() },
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = content, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "内核 ${v.kernelVersion.ifBlank { "未知" }} · App ${KpmVersions.BUNDLED_KERNEL_VERSION}",
                    style = MaterialTheme.typography.titleSmall,
                    color = content
                )
                Text(
                    versionBarHint(v.status),
                    style = MaterialTheme.typography.bodySmall,
                    color = content
                )
            }
            Icon(Icons.Default.Info, null, tint = content, modifier = Modifier.size(16.dp))
        }
    }
}

private fun versionBarHint(status: KpmVersions.VStatus): String = when (status) {
    KpmVersions.VStatus.MATCH -> "版本一致，全部功能可用"
    KpmVersions.VStatus.APP_OLDER -> "内核比 App 新，部分新功能可能未展示"
    KpmVersions.VStatus.KERNEL_OLDER -> "内核版本偏旧，建议重新加载"
    KpmVersions.VStatus.UNSUPPORTED -> "内核不支持版本查询，说明版本过旧，请重新加载"
    KpmVersions.VStatus.UNKNOWN -> "版本读取失败，点击查看说明"
}

private fun versionStatusText(status: KpmVersions.VStatus): String = when (status) {
    KpmVersions.VStatus.MATCH -> "一致"
    KpmVersions.VStatus.APP_OLDER -> "内核较新"
    KpmVersions.VStatus.KERNEL_OLDER -> "内核偏旧，需重新加载"
    KpmVersions.VStatus.UNSUPPORTED -> "不支持版本查询（过旧）"
    KpmVersions.VStatus.UNKNOWN -> "未知"
}

@Composable
private fun versionStatusColor(status: KpmVersions.VStatus): Color = when (status) {
    KpmVersions.VStatus.MATCH -> MaterialTheme.colorScheme.primary
    KpmVersions.VStatus.UNSUPPORTED, KpmVersions.VStatus.KERNEL_OLDER ->
        MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.tertiary
}

@Composable
private fun BigCardContent(
    title: String,
    value: String,
    hint: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean
) {
    val c = if (active) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c)
            Spacer(Modifier.weight(1f))
            Icon(icon, null, tint = c)
        }
        Column {
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = c)
            Text(
                hint,
                style = MaterialTheme.typography.labelSmall,
                color = c.copy(alpha = 0.7f),
                maxLines = 2
            )
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun StateRow(label: String, value: String, valueColor: Color? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

private enum class Tone { WARNING, ERROR }

@Composable
private fun WarningCard(
    title: String,
    body: String,
    tone: Tone,
    compact: Boolean = false
) {
    val container = when (tone) {
        Tone.WARNING -> MaterialTheme.colorScheme.tertiaryContainer
        Tone.ERROR -> MaterialTheme.colorScheme.errorContainer
    }
    val content = when (tone) {
        Tone.WARNING -> MaterialTheme.colorScheme.onTertiaryContainer
        Tone.ERROR -> MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        color = container,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(if (compact) 12.dp else 16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                Icons.Default.Warning, null, tint = content,
                modifier = Modifier.size(if (compact) 16.dp else 20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = content)
                if (!compact) Spacer(Modifier.height(4.dp))
                Text(
                    body,
                    style = if (compact) MaterialTheme.typography.bodySmall
                    else MaterialTheme.typography.bodyMedium,
                    color = content
                )
            }
        }
    }
}

// ====================================================================== 版本弹窗

@Composable
private fun VersionDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showVersionDialog) return
    val v = state.version
    AlertDialog(
        onDismissRequest = { vm.closeVersionDialog() },
        icon = {
            Icon(
                if (v.needsReload) Icons.Default.Error else Icons.Default.Info, null,
                tint = if (v.needsReload) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("内核版本") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StateRow("内核返回", state.versionRaw.ifBlank { "(空)" })
                StateRow("解析版本", v.kernelVersion.ifBlank { "-" })
                StateRow("App 内置", KpmVersions.BUNDLED_KERNEL_VERSION)
                HorizontalDivider()
                Text(
                    when (v.status) {
                        KpmVersions.VStatus.MATCH ->
                            "内核版本与 App 内置版本一致，所有控制项均可用。"
                        KpmVersions.VStatus.APP_OLDER ->
                            "内核（${v.kernelVersion}）比 App 内置（${KpmVersions.BUNDLED_KERNEL_VERSION}）新，App 可能还没有对应的界面入口，建议更新 App。"
                        KpmVersions.VStatus.KERNEL_OLDER ->
                            "内核（${v.kernelVersion}）比 App 内置（${KpmVersions.BUNDLED_KERNEL_VERSION}）旧，部分新控制项不可用，建议重新加载模块。"
                        KpmVersions.VStatus.UNSUPPORTED ->
                            "内核不支持版本查询命令（V:Q），说明当前加载的是旧版 MioKPM。旧版缺少自定义目录防护、掩码控制、拦截记录等功能，请重新加载模块。"
                        KpmVersions.VStatus.UNKNOWN ->
                            "无法读取内核版本。可尝试重新加载模块；若持续失败，请确认 MioKPM 已正确加载。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (v.needsReload) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface
                )
                if (v.needsReload) {
                    Text(
                        "重新加载会先解锁并卸载当前模块，再加载 App 内置的新版本，期间防护会短暂中断。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (v.needsReload) {
                TextButton(onClick = {
                    vm.closeVersionDialog()
                    vm.openSetupDialog()
                }) { Text("重新加载") }
            } else {
                TextButton(onClick = { vm.closeVersionDialog() }) { Text("关闭") }
            }
        },
        dismissButton = if (v.needsReload) {
            { TextButton(onClick = { vm.closeVersionDialog() }) { Text("取消") } }
        } else null
    )
}

// ====================================================================== hook 失败弹窗

@Composable
private fun HookFailuresDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showHooksDialog) return
    AlertDialog(
        onDismissRequest = { vm.closeHooksDialog() },
        title = { Text("Hook 安装状态") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "以下 hook 未能安装，相关防护会失效。部分内核符号未导出属于正常现象。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                if (state.hookFailures.isEmpty()) {
                    Text("全部 hook 安装成功", color = MaterialTheme.colorScheme.primary)
                } else {
                    state.hookFailures.forEach { f ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Error, null, Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(f.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                f.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                HorizontalDivider()
                Text("原始返回", style = MaterialTheme.typography.labelSmall)
                Text(
                    state.hookRaw.ifBlank { "(空)" },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "说明：blkdev-get 在多数内核上失败（blkdev_get_by_dev 未导出）属正常现象，不影响主防护。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = { vm.closeHooksDialog() }) { Text("关闭") } }
    )
}

// ====================================================================== 受保护目录说明

@Composable
private fun ProtectedDirsDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showProtectedDirsDialog) return
    val fixed = listOf(
        "/dev/ufs-bsg", "/dev/bsg", "/dev/sg", "/proc/sysrq-",
        "/config/usb", "/sys/class/android_usb", "/dev/socket/prop",
        "/data/adb", "所有块设备 (/dev/block/)"
    )
    AlertDialog(
        onDismissRequest = { vm.closeProtectedDirsDialog() },
        title = { Text("内置保护范围") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "以下路径由内核模块自身逻辑保护，不需要也无法通过添加规则修改：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                fixed.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Lock, null, Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(p, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("附加拦截行为", style = MaterialTheme.typography.titleSmall)
                listOf(
                    "• 拦截加载新的内核模块 (init_module / finit_module)",
                    "• 拦截卸载本模块 (delete_module，需先解锁)",
                    "• 拦截 kill / tkill / tgkill 向 init 发送信号"
                ).forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.closeProtectedDirsDialog() }) { Text("关闭") }
        }
    )
}

// ====================================================================== 自定义目录弹窗

@Composable
private fun CustomDirDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showCustomDirDialog) return
    var input by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { vm.closeCustomDirDialog() },
        title = { Text("保护目录") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WarningCard(
                    title = "不能加系统目录",
                    body = "像 /data、/system、/proc、/sdcard 根目录这类路径一旦被拦截，系统会无法写入、开机失败。" +
                        "App 会拒绝这些路径，但请只添加你自己的文件夹，例如 /storage/emulated/0/备份。",
                    tone = Tone.WARNING,
                    compact = true
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("目录路径") },
                        placeholder = { Text("/storage/emulated/0/...") },
                        singleLine = true
                    )
                    IconButton(
                        onClick = {
                            if (input.isNotBlank()) {
                                vm.addCustomDir(input)
                                input = ""
                            }
                        },
                        enabled = input.isNotBlank()
                    ) {
                        Icon(Icons.Default.Add, "添加", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Text(
                    "内部存储会自动补充物理路径（/data/media/0/...），防止应用绕开 FUSE 访问。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                if (state.customDirs.isEmpty()) {
                    Text(
                        "还没有保护目录",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.customDirs.forEach { entry ->
                        DirRow(entry) { vm.removeCustomDir(entry.path) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.closeCustomDirDialog() }) { Text("关闭") }
        }
    )
}

@Composable
private fun DirRow(entry: CustomDirEntry, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.Folder, null, Modifier.size(16.dp),
            tint = if (entry.mirrored) MaterialTheme.colorScheme.outline
            else MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.path,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (entry.mirrored) {
                Text(
                    "自动补充的等价路径",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, "删除", tint = MaterialTheme.colorScheme.error)
        }
    }
}

// ====================================================================== 危险路径提示

@Composable
private fun DangerPathDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showDangerPathDialog) return
    AlertDialog(
        onDismissRequest = { vm.dismissDangerPathDialog() },
        icon = {
            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
        },
        title = { Text("这个目录不能保护") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(state.dangerPathMessage, style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider()
                Text(
                    "可以这样选：把范围收窄到具体的子文件夹，例如\n" +
                        "/storage/emulated/0/我的备份\n" +
                        "/storage/emulated/0/DCIM/Camera",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.dismissDangerPathDialog() }) { Text("知道了") }
        }
    )
}

// ====================================================================== 掩码弹窗

@Composable
private fun MaskDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showMaskDialog) return
    AlertDialog(
        onDismissRequest = { vm.closeMaskDialog() },
        title = { Text("拦截哪些操作") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "选择要阻止的操作。读取文件始终允许。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                KpmDirs.Op.entries.forEach { op ->
                    val checked = KpmDirs.Op.fromMask(state.mask).contains(op)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.toggleMaskBit(op, !checked) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(vertical = 6.dp)
                        ) {
                            Text(op.label, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                op.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = checked,
                            onCheckedChange = { vm.toggleMaskBit(op, it) }
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(
                    "当前设置：0x${KpmDirs.formatMask(state.mask)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.maskDefault() }, modifier = Modifier.weight(1f)) {
                        Text("推荐")
                    }
                    OutlinedButton(onClick = { vm.maskAll() }, modifier = Modifier.weight(1f)) {
                        Text("全部阻止")
                    }
                    OutlinedButton(onClick = { vm.maskNone() }, modifier = Modifier.weight(1f)) {
                        Text("全部允许")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.closeMaskDialog() }) { Text("完成") }
        }
    )
}

// ====================================================================== 拦截记录

@Composable
private fun RecordsDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showRecordsDialog) return
    AlertDialog(
        onDismissRequest = { vm.closeRecordsDialog() },
        title = { Text("拦截记录") },
        text = {
            if (state.records.isEmpty()) {
                Text("暂无拦截记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    items(state.records) { rec ->
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    rec.opLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    rec.comm,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    rec.timeText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                rec.path,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            HorizontalDivider(
                                Modifier.padding(top = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.closeRecordsDialog() }) { Text("关闭") }
        },
        dismissButton = {
            TextButton(onClick = { vm.clearRecords() }) { Text("清空记录") }
        }
    )
}

@Composable
private fun CapacityDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showCapacityDialog) return
    var text by remember { mutableStateOf(state.recordCapacity.toString()) }
    AlertDialog(
        onDismissRequest = { vm.closeCapacityDialog() },
        title = { Text("记录容量") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "保留最近 ${KpmVersions.MIN_RECORD_CAPACITY}~${KpmVersions.MAX_RECORD_CAPACITY} 条拦截记录。" +
                        "修改后旧记录会被清空。",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(2) },
                    label = { Text("条数") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { text.toIntOrNull()?.let { vm.setRecordCapacity(it) } },
                enabled = text.toIntOrNull() != null
            ) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = { vm.closeCapacityDialog() }) { Text("取消") }
        }
    )
}

// ====================================================================== 开机自启警告

@Composable
private fun AutoStartWarningDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showAutoStartWarning) return
    AlertDialog(
        onDismissRequest = { vm.dismissAutoStartWarning() },
        icon = {
            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
        },
        title = { Text("确定要开启开机自动加载？") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "建议不要开启。",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    "这个功能还没有经过大量稳定性测试，而且「不会」在出错时自动取消加载：" +
                        "如果模块在开机早期加载失败，或者和某些系统服务起冲突，可能会一直卡在重启循环里。\n\n" +
                        "推荐做法：保持关闭，每次开机进入桌面后，自己打开这个页面点一下「开启防护」，效果是一样的。\n\n" +
                        "如果你确实需要自动加载，请先确认自己能进安全模式，或者能用 Recovery 删掉 " +
                        "/data/adb/service.d/kpm_autostart.sh 这个脚本。",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.confirmAutoStart() },
                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) { Text("我已了解，仍然开启") }
        },
        dismissButton = {
            TextButton(onClick = { vm.dismissAutoStartWarning() }) { Text("保持关闭") }
        }
    )
}

// ====================================================================== 电源菜单

@Composable
private fun PowerMenuDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showPowerMenu) return
    val actions = listOf(
        "重启" to "reboot",
        "软重启（重启 Zygote）" to "soft_reboot",
        "重启到 Recovery" to "recovery",
        "重启到 Bootloader" to "bootloader",
        "重启到 Download" to "download",
        "重启到 EDL" to "edl"
    )
    AlertDialog(
        onDismissRequest = { vm.closePowerMenu() },
        title = { Text("电源与重启") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                actions.forEach { (label, action) ->
                    Text(
                        label,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                vm.execPower(action)
                                vm.closePowerMenu()
                            }
                            .padding(vertical = 12.dp),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.closePowerMenu() }) { Text("取消") }
        }
    )
}

// ====================================================================== Root 管理器信息

@Composable
private fun ManagerDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showManagerDialog) return
    AlertDialog(
        onDismissRequest = { vm.closeManagerDialog() },
        title = { Text("Root 管理器") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.managers.isEmpty()) {
                    Text(
                        "没有检测到可自动调用的 Root 管理器。\n\n" +
                            "安装 KPatch-Next 时会把模块包保存到 " +
                            KpmDirs.FALLBACK_SAVE_DIR + "，由你手动刷入。",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Text(
                        "检测到以下管理器，会按顺序尝试用命令行安装模块：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    state.managers.forEachIndexed { i, m ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.CheckCircle, null, Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("${i + 1}. ${m.displayName}", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    m.binary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Text(
                        "如果全部安装失败，模块包会被复制到 " + KpmDirs.FALLBACK_SAVE_DIR +
                            "，届时请在该管理器里手动刷入。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.closeManagerDialog() }) { Text("关闭") }
        }
    )
}

// ====================================================================== 一键卸载

@Composable
private fun UnloadConfirmDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showUnloadConfirm) return
    AlertDialog(
        onDismissRequest = { vm.dismissUnload() },
        icon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("卸载内核模块？") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "卸载后所有「目录防护」会立即失效，需要重新加载才能恢复。",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "解锁与卸载会由 App 连续完成，不需要你手动卡时间。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.unloadNow() },
                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) { Text("确认卸载") }
        },
        dismissButton = {
            TextButton(onClick = { vm.dismissUnload() }) { Text("取消") }
        }
    )
}

@Composable
private fun UnloadConsoleDialog(state: KpmUiState, vm: KpmViewModel) {
    if (!state.showUnloadConsole) return
    val done = !state.unloadRunning
    val ok = state.unloadResult == "模块已卸载"

    AlertDialog(
        onDismissRequest = { if (done) vm.closeUnloadConsole() },
        icon = {
            when {
                !done -> CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                ok -> Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                else -> Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error)
            }
        },
        title = {
            Text(
                when {
                    !done -> "正在卸载"
                    ok -> "已卸载"
                    else -> "卸载未完成"
                }
            )
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (done && !ok) {
                    Text(state.unloadResult, style = MaterialTheme.typography.bodySmall)
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier
                            .heightIn(max = 260.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        if (state.unloadLines.isEmpty()) {
                            Text(
                                "准备中…",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            state.unloadLines.forEach { line ->
                                Text(
                                    line.ifEmpty { " " },
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = when {
                                        line.startsWith("✓") || line.startsWith("▶") ->
                                            MaterialTheme.colorScheme.primary
                                        line.startsWith("✗") ->
                                            MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (done) {
                TextButton(onClick = { vm.closeUnloadConsole() }) { Text("完成") }
            }
        }
    )
}
