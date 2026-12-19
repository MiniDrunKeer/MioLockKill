package mio.lock.kill.ui.miuix.page.protect

import mio.lock.kill.ui.common.toast.MioToasterHolder

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.MyApplication
import mio.lock.kill.core.auth.AuthModeManager
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.common.viewmodel.protect.*
import mio.lock.kill.ui.common.viewmodel.setting.TriggerConfigStore
import mio.lock.kill.ui.common.viewmodel.whitelist.WhitelistViewModel
import mio.lock.kill.ui.miuix.page.protect.component.*

@Composable
fun MiuixProtectScreen(
    modifier: Modifier = Modifier,
    viewModel: ProtectViewModel = viewModel(),
    autoProtectViewModel: AutoProtectViewModel = viewModel(),
    whitelistViewModel: WhitelistViewModel = viewModel()
) {
    LaunchedEffect(Unit) {
        ProtectViewModelHolder.setViewModel(viewModel)
        AutoProtectViewModelHolder.setViewModel(autoProtectViewModel)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val autoState by autoProtectViewModel.state.collectAsStateWithLifecycle()
    val whitelistApps by whitelistViewModel.apps.collectAsStateWithLifecycle()
    val iconCache by whitelistViewModel.iconCache.collectAsStateWithLifecycle()

    val focusManager = LocalFocusManager.current
    val context = MyApplication.instance ?: return

    val prefs = remember { context.getSharedPreferences("protect_ui_prefs", Context.MODE_PRIVATE) }
    var currentMode by remember { mutableIntStateOf(prefs.getInt("protect_mode_ui", 0)) }

    var showConfigDialog by remember { mutableStateOf(false) }
    var showModeSelector by remember { mutableStateOf(false) }
    var showWhitelistDialog by remember { mutableStateOf(false) }
    var showRecordDialog by remember { mutableStateOf(false) }
    var accessibilityError by remember { mutableStateOf<String?>(null) }
    var editingNormal by remember { mutableStateOf(false) }
    var editingFull by remember { mutableStateOf(false) }

    var normalTrigger by remember { mutableStateOf(TriggerConfigStore.loadNormal(context)) }
    var fullTrigger by remember { mutableStateOf(TriggerConfigStore.loadFull(context)) }

    // 单选应用（普通模式）
    val singleSelectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val data = result.data ?: return@rememberLauncherForActivityResult
            val packageName = data.getStringExtra(mio.lock.kill.AppSelectorActivity.RESULT_PACKAGE_NAME)
            if (!packageName.isNullOrEmpty()) {
                viewModel.dispatch(ProtectViewAction.UpdatePackage(packageName))
                MioToasterHolder.success("已选择: $packageName")
            }
        }
    }

    // 多选应用（白名单添加）
    val multiSelectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val data = result.data ?: return@rememberLauncherForActivityResult
            val pkgNames = data.getStringExtra(mio.lock.kill.AppSelectorActivity.RESULT_PACKAGE_NAMES)
            if (!pkgNames.isNullOrEmpty()) {
                val pkgs = pkgNames.split(",").filter { it.isNotEmpty() }
                whitelistViewModel.add(pkgs)
                MioToasterHolder.success("已添加 ${pkgs.size} 个应用")
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.reconcileProtectionState(force = true)
        autoProtectViewModel.reconcileRunningState()
        normalTrigger = TriggerConfigStore.loadNormal(context)
        fullTrigger = TriggerConfigStore.loadFull(context)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ProtectEvent.SelectApp -> {
                    val intent = Intent(context, mio.lock.kill.AppSelectorActivity::class.java)
                    intent.putExtra(mio.lock.kill.AppSelectorActivity.EXTRA_MODE, mio.lock.kill.AppSelectorActivity.MODE_SINGLE)
                    singleSelectLauncher.launch(intent)
                }
                is ProtectEvent.OpenApp -> {
                    val pkg = viewModel.uiState.value.packageName.trim()
                    try {
                        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                        if (launchIntent != null) {
                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(launchIntent)
                        }
                    } catch (e: Exception) {}
                }
                is ProtectEvent.ShowToast -> MioToasterHolder.show(event.message, event.type)
                is ProtectEvent.ShowProtectionResult -> MioToasterHolder.show(event.message, if (event.success) com.dokar.sonner.ToastType.Success else com.dokar.sonner.ToastType.Error)
                is ProtectEvent.ShowAccessibilityFailed -> accessibilityError = event.reason
                else -> {}
            }
        }
    }

    LaunchedEffect(Unit) {
        autoProtectViewModel.events.collect { event ->
            when (event) {
                is AutoProtectEvent.ShowToast -> MioToasterHolder.show(event.message, event.type)
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ★ 1. 顶部大卡片（左右布局）
        item {
            MiuixProtectHeader(
                isProtectionActive = if (currentMode == 2) autoState.isActive else uiState.isProtectionActive,
                protectMode = when(currentMode) { 1 -> "全面模式"; 2 -> "自动模式"; else -> "普通模式" },
                authMode = uiState.authMode,
                whitelistCount = whitelistApps.size,
                isFullProtection = currentMode == 1,
                onToggleProtection = {
                    if (currentMode == 2) {
                        autoProtectViewModel.dispatch(AutoProtectAction.ToggleProtection)
                    } else {
                        if (uiState.isProtectionActive) {
                            // 已开启，点击关闭
                            viewModel.dispatch(ProtectViewAction.ToggleProtection)
                        } else {
                            // ★ 修改：未开启，点击“点击激活”跳转到内置 Adb 界面
                            context.startActivity(Intent(context, dev.stellar.hijack.MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                        }
                    }
                },
                onSelectRange = { showModeSelector = true },
                onOpenWhitelist = { showWhitelistDialog = true }
            )
        }

        // ★ 2. 普通模式
        if (currentMode == 0) {
            item { MiuixProtectWarningCard(normalTrigger = normalTrigger) }
            item {
                MiuixPackageInputRow(
                    packageName = uiState.packageName,
                    onPackageChange = { viewModel.dispatch(ProtectViewAction.UpdatePackage(it)) },
                    onOpenApp = { focusManager.clearFocus(); viewModel.dispatch(ProtectViewAction.OpenApp) },
                    onSelectApp = { focusManager.clearFocus(); viewModel.dispatch(ProtectViewAction.SelectApp) }
                )
            }
            item {
                MiuixShortcutCard(
                    normalTrigger = normalTrigger, fullTrigger = fullTrigger, isFullProtection = false,
                    onEditNormal = { editingNormal = true }, onEditFull = { editingFull = true }
                )
            }
            item {
                MiuixProtectMainButton(
                    isProtectionActive = uiState.isProtectionActive,
                    isStartingProtection = uiState.isStartingProtection,
                    keepAliveEnabled = uiState.keepAliveEnabled,
                    onToggle = {
                        if (!uiState.isProtectionActive && uiState.packageName.isBlank()) {
                            MioToasterHolder.show("普通模式请先选择目标应用包名")
                        } else {
                            viewModel.dispatch(ProtectViewAction.ToggleProtection)
                        }
                    },
                    onLongPress = {
                        if (uiState.keepAliveEnabled) viewModel.dispatch(ProtectViewAction.DisableKeepAlive)
                        else if (!uiState.isProtectionActive) MioToasterHolder.show("请先开启防护")
                        else viewModel.dispatch(ProtectViewAction.EnableKeepAlive)
                    }
                )
            }
        }

        // ★ 3. 全面模式
        if (currentMode == 1) {
            item { MiuixProtectWarningCard(normalTrigger = fullTrigger) }
            item {
                MiuixShortcutCard(
                    normalTrigger = normalTrigger, fullTrigger = fullTrigger, isFullProtection = true,
                    onEditNormal = { editingNormal = true }, onEditFull = { editingFull = true }
                )
            }
            item {
                MiuixProtectMainButton(
                    isProtectionActive = uiState.isProtectionActive,
                    isStartingProtection = uiState.isStartingProtection,
                    keepAliveEnabled = uiState.keepAliveEnabled,
                    onToggle = { viewModel.dispatch(ProtectViewAction.ToggleProtection) },
                    onLongPress = {
                        if (uiState.keepAliveEnabled) viewModel.dispatch(ProtectViewAction.DisableKeepAlive)
                        else if (!uiState.isProtectionActive) MioToasterHolder.show("请先开启防护")
                        else viewModel.dispatch(ProtectViewAction.EnableKeepAlive)
                    }
                )
            }
        }

        // ★ 4. 自动模式
        if (currentMode == 2) {
            item {
                MiuixAutoProtectControlRow(
                    isActive = autoState.isActive,
                    todayBlockCount = autoState.records.size,
                    onToggle = { autoProtectViewModel.dispatch(AutoProtectAction.ToggleProtection) },
                    onOpenHistory = { showRecordDialog = true }
                )
            }
            item {
                MiuixAutoProtectDetectSection(
                    autoState = autoState,
                    onToggleVolume = { autoProtectViewModel.dispatch(AutoProtectAction.ToggleVolumeDetect(it)) },
                    onToggleOverlay = { autoProtectViewModel.dispatch(AutoProtectAction.ToggleOverlayDetect(it)) },
                    onToggleA11y = { autoProtectViewModel.dispatch(AutoProtectAction.ToggleA11yOverlayDetect(it)) },
                    onOpenWallpaper = { }
                )
            }
        }

        // ★ 5. 底部设备信息
        item { MiuixDeviceInfoCard() }
        item { Spacer(Modifier.height(24.dp)) }
    }

    // ===== 弹窗区域 =====

    // 白名单弹窗
    if (showWhitelistDialog) {
        MiuixWhitelistDialog(
            apps = whitelistApps,
            iconCache = iconCache,
            onRemoveBatch = { whitelistViewModel.removeBatch(it) },
            onRemoveSingle = { whitelistViewModel.remove(it) },
            onAddApps = {
                showWhitelistDialog = false
                val intent = Intent(context, mio.lock.kill.AppSelectorActivity::class.java)
                intent.putExtra(mio.lock.kill.AppSelectorActivity.EXTRA_MODE, mio.lock.kill.AppSelectorActivity.MODE_MULTI)
                multiSelectLauncher.launch(intent)
            },
            onImport = { },
            onExport = { },
            onDismiss = { showWhitelistDialog = false }
        )
    }

    // 模式选择
    if (showModeSelector) {
        MiuixModeSelectorDialog(
            currentMode = currentMode,
            onModeSelected = {
                currentMode = it
                prefs.edit().putInt("protect_mode_ui", it).apply()
                showModeSelector = false
            },
            onDismiss = { showModeSelector = false }
        )
    }

    // 拦截历史
    if (showRecordDialog) {
        MiuixAutoProtectRecordDialog(
            records = autoState.records,
            onClear = { autoProtectViewModel.dispatch(AutoProtectAction.ClearRecords) },
            onDismiss = { showRecordDialog = false }
        )
    }

    // 配置/编辑/无障碍等
    if (showConfigDialog) {
        val hasRoot = AuthModeManager.isRootAvailable()
        val hasShizuku = AuthModeManager.isShizukuAvailable()
        MiuixProtectConfigDialog(
            initialAuthMode = uiState.preferredAuthMode,
            initialIsFull = uiState.isFullProtection,
            hasRoot = hasRoot,
            hasShizuku = hasShizuku,
            onConfirm = { mode, isFull ->
                if (mode != uiState.preferredAuthMode) viewModel.dispatch(ProtectViewAction.SetAuthMode(mode))
                if (isFull != uiState.isFullProtection) viewModel.dispatch(ProtectViewAction.ToggleFullProtection(isFull))
                showConfigDialog = false
            },
            onDismiss = { showConfigDialog = false }
        )
    }
    if (editingNormal) {
        mio.lock.kill.ui.miuix.page.setting.component.MiuixTriggerConfigDialog(
            title = "普通模式触发方式", initial = normalTrigger, isFull = false,
            onDismiss = { editingNormal = false },
            onConfirm = { cfg ->
                normalTrigger = cfg
                TriggerConfigStore.saveNormal(context, cfg)
                mio.lock.kill.MyAccessibilityService.getInstance()?.reloadTriggerConfigs()
                editingNormal = false
            }
        )
    }
    if (editingFull) {
        mio.lock.kill.ui.miuix.page.setting.component.MiuixTriggerConfigDialog(
            title = "全面模式触发方式", initial = fullTrigger, isFull = true,
            onDismiss = { editingFull = false },
            onConfirm = { cfg ->
                fullTrigger = cfg
                TriggerConfigStore.saveFull(context, cfg)
                mio.lock.kill.MyAccessibilityService.getInstance()?.reloadTriggerConfigs()
                editingFull = false
            }
        )
    }
    if (uiState.showFullProtectionResult) {
        MiuixFullProtectionResultDialog(
            success = uiState.fullProtectionSuccess,
            count = uiState.fullProtectionCount,
            onDismiss = { viewModel.dispatch(ProtectViewAction.DismissResult) }
        )
    }
    accessibilityError?.let { err ->
        MiuixAccessibilityErrorDialog(
            reason = err,
            onCopy = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("accessibility_error", "无障碍启动失败\n原因：$err\n\n完整日志请到「日志」页导出。"))
                MioToasterHolder.error("失败信息已复制")
            },
            onDismiss = { accessibilityError = null }
        )
    }
}