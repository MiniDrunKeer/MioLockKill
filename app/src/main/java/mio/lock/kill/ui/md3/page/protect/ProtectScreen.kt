package mio.lock.kill.ui.md3.page.protect

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import mio.lock.kill.ui.md3.page.toolbox.ToolRegistry
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.AppSelectorActivity
import mio.lock.kill.MyApplication
import mio.lock.kill.core.rescue.RescueAdmin
import mio.lock.kill.ui.common.toast.MioToasterHolder
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.common.viewmodel.protect.*
import mio.lock.kill.ui.common.viewmodel.setting.TriggerConfigStore
import mio.lock.kill.ui.common.viewmodel.whitelist.WhitelistAppData
import mio.lock.kill.ui.common.viewmodel.whitelist.WhitelistViewModel
import mio.lock.kill.ui.md3.page.protect.component.DetectSwitchRow
import mio.lock.kill.ui.common.dialog.MioSponsorPromptDialog
import mio.lock.kill.ui.md3.page.protect.component.SectionTitle
import mio.lock.kill.ui.md3.page.protect.component.WallpaperProtectDialog
import mio.lock.kill.ui.md3.page.protect.component.WallpaperProtectRow
import mio.lock.kill.ui.md3.page.protect.component.*
import mio.lock.kill.ui.md3.page.quarantine.QuarantineScreen
import mio.lock.kill.core.protect.ScriptsScreen
import mio.lock.kill.core.protect.SovereignSuppressor
import mio.lock.kill.ui.md3.page.setting.component.TriggerConfigDialogM3
import mio.lock.kill.ui.md3.page.whitelist.component.WhitelistExportDialog
import mio.lock.kill.ui.md3.page.whitelist.component.WhitelistImportDialog
import mio.lock.kill.ui.md3.page.whitelist.component.WhitelistItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProtectScreen(
    modifier: Modifier = Modifier,
    protectViewModel: ProtectViewModel = viewModel(),
    autoProtectViewModel: AutoProtectViewModel = viewModel(),
    whitelistViewModel: WhitelistViewModel = viewModel()
) {
    LaunchedEffect(Unit) {
        ProtectViewModelHolder.setViewModel(protectViewModel)
        AutoProtectViewModelHolder.setViewModel(autoProtectViewModel)
    }

    val protectState by protectViewModel.uiState.collectAsStateWithLifecycle()
    val autoState by autoProtectViewModel.state.collectAsStateWithLifecycle()
    val whitelistApps by whitelistViewModel.apps.collectAsStateWithLifecycle()
    val iconCache by whitelistViewModel.iconCache.collectAsStateWithLifecycle()

    val context = MyApplication.instance ?: return
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val prefs = remember { context.getSharedPreferences("protect_ui_prefs", Context.MODE_PRIVATE) }

    var showWhitelistDialog by remember { mutableStateOf(false) }
    var accessibilityError by remember { mutableStateOf<String?>(null) }

    var editingNormal by remember { mutableStateOf(false) }
    var editingFull by remember { mutableStateOf(false) }
    var normalTrigger by remember { mutableStateOf(TriggerConfigStore.loadNormal(context)) }
    var fullTrigger by remember { mutableStateOf(TriggerConfigStore.loadFull(context)) }

    var sovereignEnabled by remember { mutableStateOf(SovereignSuppressor.isEnabled(context)) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showRecordDialog by remember { mutableStateOf(false) }
    var showQuarantineScreen by remember { mutableStateOf(false) }
    var showScriptsScreen by remember { mutableStateOf(false) }
    var showRescueSettings by remember { mutableStateOf(false) }
    var showNoticeScreen by remember { mutableStateOf(false) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var showFeedbackScreen by remember { mutableStateOf(false) }
    val unreadNotice by mio.lock.kill.core.notice.NoticeCenter.unread.collectAsStateWithLifecycle()
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<mio.lock.kill.core.net.YunjuApi.UpdateData?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var hasUpdate by remember { mutableStateOf(false) }
    var rescueEnabled by remember { mutableStateOf(false) }
    var strengthExpanded by remember { mutableStateOf(false) }
    var showStrengthDetail by remember { mutableStateOf(false) }
    var showSponsor by remember { mutableStateOf(false) }
    var showSponsorQr by remember { mutableStateOf(false) }
    var showSponsorList by remember { mutableStateOf(false) }


    // 当前模式枚举
    val guardMode = GuardMode.DEFAULT

    // 是否有提权通道（决定保活开关是否可用）
    val hasPrivilege = remember {
        mio.lock.kill.core.guard.GuardManager.hasPrivilege(context)
    }

    // 拦截动态：自动模式记录 + 远程通知
    val interceptEntries = remember(autoState.records) {
        autoState.records.map { r ->
            InterceptEntry(
                title = if (r.appName.isNotBlank()) r.appName else r.packageName,
                detail = if (r.actionLabels.isNotBlank()) r.actionLabels else r.reason,
                timestamp = r.timestamp,
                kind = if (r.success) InterceptEntry.Kind.BLOCKED else InterceptEntry.Kind.NOTICE
            )
        }.sortedByDescending { it.timestamp }
    }

    // 拦截强度评分用到的辅助状态
    var quarantineCount by remember { mutableIntStateOf(0) }
    var ownerTick by remember { mutableIntStateOf(0) }
    // 悬浮球：开关状态 + 详细设置弹窗
    var floatBallEnabled by remember { mutableStateOf(mio.lock.kill.core.protect.RescueSettings.floatBallEnabled(context)) }
    var showFloatBallSettings by remember { mutableStateOf(false) }

    // 拦截强度评分：随模式、保活、救援、隔离、检测项实时变化
    val detectionStates = remember(
        autoState.volumeDetectEnabled,
        autoState.wallpaperDetectEnabled,
        autoState.overlayDetectEnabled,
        autoState.a11yOverlayDetectEnabled
    ) {
        listOf(
            mio.lock.kill.core.protect.ProtectScore.DetectionState(
                "volume", "音量键检测", "连按音量键触发处置", autoState.volumeDetectEnabled
            ),
            mio.lock.kill.core.protect.ProtectScore.DetectionState(
                "wallpaper", "壁纸检测", "锁定壁纸被替换时告警", autoState.wallpaperDetectEnabled
            ),
            mio.lock.kill.core.protect.ProtectScore.DetectionState(
                "overlay", "悬浮窗检测", "识别整屏覆盖层", autoState.overlayDetectEnabled
            ),
            mio.lock.kill.core.protect.ProtectScore.DetectionState(
                "a11y", "无障碍覆盖检测", "识别无障碍浮层滥用", autoState.a11yOverlayDetectEnabled
            )
        )
    }

    val strength = remember(
        autoState.keepAliveEnabled,
        protectState.keepAliveEnabled,
        rescueEnabled,
        quarantineCount,
        detectionStates,
        ownerTick
    ) {
        mio.lock.kill.core.protect.ProtectScore.compute(
            context = context,
            mode = guardMode,
            keepAliveEnabled = autoState.keepAliveEnabled,
            rescueEnabled = rescueEnabled,
            quarantineCount = quarantineCount,
            detectionItems = detectionStates,
        )
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        protectViewModel.reconcileProtectionState(force = true)
        autoProtectViewModel.reconcileRunningState()
        normalTrigger = TriggerConfigStore.loadNormal(context)
        fullTrigger = TriggerConfigStore.loadFull(context)
        scope.launch(Dispatchers.IO) {
            val r = mio.lock.kill.core.protect.ProtectRescue.isRunning(context)
            withContext(Dispatchers.Main) { rescueEnabled = r }
        }
        // 进入 App 时请求一次通知（不轮询，避免拖垮服务器）
        scope.launch(Dispatchers.IO) {
            mio.lock.kill.core.notice.NoticeCenter.refresh(context)
        }
    }

    val appSelectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data ?: return@rememberLauncherForActivityResult
            val pkgName = data.getStringExtra(AppSelectorActivity.RESULT_PACKAGE_NAME)
            if (!pkgName.isNullOrEmpty()) {
                protectViewModel.dispatch(ProtectViewAction.UpdatePackage(pkgName))
                MioToasterHolder.success("已选择: $pkgName")
            }
        }
    }

    LaunchedEffect(Unit) {
        protectViewModel.events.collect { event ->
            when (event) {
                is ProtectEvent.SelectApp -> {
                    val intent = Intent(context, AppSelectorActivity::class.java)
                    intent.putExtra(AppSelectorActivity.EXTRA_MODE, AppSelectorActivity.MODE_SINGLE)
                    appSelectLauncher.launch(intent)
                }
                is ProtectEvent.OpenApp -> {
                    val pkg = protectViewModel.uiState.value.packageName.trim()
                    try {
                        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                        if (launchIntent != null) context.startActivity(launchIntent)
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

    if (showQuarantineScreen) {
        QuarantineScreen(onBack = { showQuarantineScreen = false })
        return
    }
    if (showScriptsScreen) {
        ScriptsScreen(onBack = { showScriptsScreen = false })
        return
    }
    if (showNoticeScreen) {
        mio.lock.kill.ui.md3.page.notice.NoticeScreen(onBack = { showNoticeScreen = false })
        return
    }
    if (showFeedbackScreen) {
        mio.lock.kill.ui.md3.page.feedback.FeedbackScreen(onBack = { showFeedbackScreen = false })
        return
    }

    if (showRescueSettings) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showRescueSettings = false }) {
            mio.lock.kill.core.protect.RescueSettingsPanel(
                context = context,
                onDismiss = { showRescueSettings = false }
            )
        }
    }
    if (showFloatBallSettings) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showFloatBallSettings = false }) {
            mio.lock.kill.core.protect.FloatBallSettingsDialog(
                context = context,
                onDismiss = { showFloatBallSettings = false }
            )
        }
    }

    // ============================================================
    // 页面主体
    //
    // 顺序：主状态 → 模式 → 拦截动态 → 保活 → 模式配置 → 白名单 → 救援/隔离
    // ============================================================
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ---- 顶部：软件名 + 三个入口 ----
        item {
            mio.lock.kill.ui.md3.page.protect.component.ProtectTopBar(
                appName = "MioLockKill",
                version = mio.lock.kill.BuildConfig.VERSION_NAME,
                noticeDot = unreadNotice > 0,
                updateDot = hasUpdate,
                onOpenUpdate = {
                    if (!checkingUpdate) {
                        checkingUpdate = true
                        scope.launch {
                            val info = withContext(Dispatchers.IO) {
                                runCatching {
                                    mio.lock.kill.core.net.YunjuApi.checkVersion()
                                }.getOrNull()
                            }
                            checkingUpdate = false
                            if (info == null) {
                                MioToasterHolder.error("检查更新失败，请检查网络")
                            } else {
                                updateInfo = info
                                hasUpdate = isNewerVersion(info.version)
                                showUpdateDialog = true
                            }
                        }
                    }
                },
                onOpenNotices = { showNoticeScreen = true },
                onOpenAnnouncement = { showAnnouncementDialog = true },
                onOpenFeedback = { showFeedbackScreen = true }
            )
        }

        // ---- 主卡片：自动防护 ----
        item {
            mio.lock.kill.ui.md3.page.protect.component.GuardHeroCard(
                isActive = autoState.isActive,
                isBusy = autoState.isStarting,
                mode = GuardMode.Auto,
                subtitle = if (autoState.isActive) {
                    "正在识别可疑锁机行为"
                } else {
                    protectState.authMode.let {
                        if (it == "None") "尚未获得授权" else "授权通道：" + it
                    }
                },
                onPrimaryAction = {
                    autoProtectViewModel.dispatch(AutoProtectAction.ToggleProtection)
                }
            )
        }

        // ---- 权限通道（防护能否启动的前提） ----
        item {
            mio.lock.kill.ui.md3.page.protect.component.PrivilegeQuickCard(
                onOpenShizuku = {
                    val ok = mio.lock.kill.ui.md3.page.protect.component.PrivilegeLinks
                        .openShizuku(context)
                    if (!ok) MioToasterHolder.error("无法打开 Shizuku")
                },
                onOpenDeviceOwner = {
                    runCatching {
                        val i = android.content.Intent(
                            context, Class.forName("mio.lock.kill.DeviceOwnerActivity")
                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(i)
                    }.onFailure {
                        mio.lock.kill.ui.md3.page.protect.component.PrivilegeLinks
                            .openDeviceAdminSettings(context)
                    }
                }
            )
        }


        // ---- 白名单 ----
        item {
            Surface(
                onClick = { showWhitelistDialog = true },
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "白名单",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (whitelistApps.isEmpty()) "暂无 · 点击添加受保护的应用"
                            else "${whitelistApps.size} 个应用免于处置",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        whitelistApps.size.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // ---- 拦截强度（附加信息） ----
        item {
            mio.lock.kill.ui.md3.page.protect.component.ProtectStrengthCard(
                score = strength,
                expanded = strengthExpanded,
                onToggleExpand = { strengthExpanded = !strengthExpanded },
                onShowDetail = { showStrengthDetail = true }
            )
        }



        // ---- 赞助 ----
        item {
            mio.lock.kill.ui.md3.page.protect.component.SponsorCard(
                onClick = { showSponsor = true }
            )
        }

        item {
            GuardInterceptFeed(
                entries = interceptEntries,
                todayCount = autoState.blockedToday,
                onOpenAll = { showRecordDialog = true }
            )
        }

        item {
            KeepAliveSwitchCard(
                enabled = autoState.keepAliveEnabled,
                supported = hasPrivilege,
                onToggle = { on ->
                    autoProtectViewModel.dispatch(
                        if (on) AutoProtectAction.EnableKeepAlive else AutoProtectAction.DisableKeepAlive
                    )
                }
            )
        }


        // ---- 检测项 ----
        item { SectionTitle("检测项") }
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(Modifier.fillMaxWidth()) {
                    DetectSwitchRow(
                        icon = Icons.Outlined.VolumeUp,
                        title = "音量修改检测",
                        description = "检测后台应用偷偷调节音量",
                        checked = autoState.volumeDetectEnabled,
                        enabled = autoState.isActive,
                        onCheckedChange = {
                            autoProtectViewModel.dispatch(AutoProtectAction.ToggleVolumeDetect(it))
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DetectSwitchRow(
                        icon = Icons.Outlined.Window,
                        title = "悬浮窗检测",
                        description = "检测全屏悬浮窗锁机",
                        checked = autoState.overlayDetectEnabled,
                        enabled = autoState.isActive,
                        onCheckedChange = {
                            autoProtectViewModel.dispatch(AutoProtectAction.ToggleOverlayDetect(it))
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DetectSwitchRow(
                        icon = Icons.Outlined.Accessibility,
                        title = "无障碍弹窗检测",
                        description = "检测无障碍浮窗锁机",
                        checked = autoState.a11yOverlayDetectEnabled,
                        enabled = autoState.isActive,
                        onCheckedChange = {
                            autoProtectViewModel.dispatch(AutoProtectAction.ToggleA11yOverlayDetect(it))
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    WallpaperProtectRow(
                        enabled = autoState.isActive,
                        protectEnabled = autoState.wallpaperProtectEnabled,
                        hasProtected = autoState.hasProtectedWallpaper,
                        onOpenDialog = { showWallpaperDialog = true },
                        onToggle = { on ->
                            if (on && !autoState.hasProtectedWallpaper) {
                                showWallpaperDialog = true
                            } else {
                                val ok = autoProtectViewModel.toggleWallpaperProtect(on)
                                if (!ok) MioToasterHolder.show("请先从相册添加并选择壁纸")
                            }
                        }
                    )
                }
            }

        }
        item { SectionTitle("救援与隔离") }
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(
                            Modifier
                                .weight(1f)
                                .clickable { showRescueSettings = true }
                        ) {
                            Text("手动救援", style = MaterialTheme.typography.titleSmall)
                            Text(
                                mio.lock.kill.core.protect.RescueSettings.summary(context),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = rescueEnabled,
                            onCheckedChange = { on ->
                                scope.launch(Dispatchers.IO) {
                                    if (on) {
                                        // 一键激活设备管理员，失败再引导手动授权
                                        if (!RescueAdmin.isActive(context)) {
                                            val activated = RescueAdmin.activateViaShell(context)
                                            if (!activated) {
                                                RescueAdmin.requestActivate(context)
                                                withContext(Dispatchers.Main) {
                                                    MioToasterHolder.info(
                                                        "请在系统页面授权设备管理员后再开启"
                                                    )
                                                }
                                                return@launch
                                            }
                                        }
                                        val ok = mio.lock.kill.core.protect.ProtectRescue.start(context)
                                        withContext(Dispatchers.Main) {
                                            if (ok) {
                                                rescueEnabled = true
                                            } else {
                                                MioToasterHolder.error("启动失败，请检查 Shizuku 或 Root")
                                            }
                                        }
                                    } else {
                                        mio.lock.kill.core.protect.ProtectRescue.stop(context)
                                        withContext(Dispatchers.Main) {
                                            rescueEnabled = false
                                        }
                                    }
                                }
                            },
                            enabled = autoState.isActive
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showFloatBallSettings = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.TouchApp,
                            contentDescription = null,
                            tint = if (floatBallEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "悬浮球触发",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (floatBallEnabled) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "轻点立刻救援，无冷却；点此设置外观与吸附",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = floatBallEnabled,
                            enabled = autoState.isActive,
                            onCheckedChange = { on ->
                                floatBallEnabled = on
                                mio.lock.kill.core.protect.RescueFloatBall.setEnabled(context, on)
                            }
                        )
                    }
                    // ---- 天上天下 唯我独尊（依赖手动救援已开启） ----
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = rescueEnabled) {
                                if (!rescueEnabled) {
                                    MioToasterHolder.warning("请先开启手动救援")
                                    return@clickable
                                }
                                if (sovereignEnabled) {
                                    SovereignSuppressor.stop(context)
                                    SovereignSuppressor.setEnabled(context, false)
                                    sovereignEnabled = false
                                    MioToasterHolder.info("唯我独尊已关闭")
                                } else {
                                    scope.launch(Dispatchers.IO) {
                                        val ok = SovereignSuppressor.start(context)
                                        SovereignSuppressor.setEnabled(context, ok)
                                        withContext(Dispatchers.Main) {
                                            if (ok) {
                                                sovereignEnabled = true
                                                MioToasterHolder.success("唯我独尊已开启")
                                            } else {
                                                MioToasterHolder.error("启动失败：需要 ADB / Shizuku 通道")
                                            }
                                        }
                                    }
                                }
                            }
                            .background(
                                if (sovereignEnabled)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f)
                                else
                                    androidx.compose.ui.graphics.Color.Transparent
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = when {
                                sovereignEnabled -> MaterialTheme.colorScheme.primary
                                rescueEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "天上天下 唯我独尊",
                                style = MaterialTheme.typography.titleSmall,
                                color = when {
                                    sovereignEnabled -> MaterialTheme.colorScheme.primary
                                    rescueEnabled -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                }
                            )
                            Text(
                                if (!rescueEnabled) "需先开启手动救援" else "无需多言",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = sovereignEnabled,
                            enabled = rescueEnabled,
                            onCheckedChange = { next ->
                                if (!rescueEnabled) {
                                    MioToasterHolder.warning("请先开启手动救援")
                                    return@Switch
                                }
                                if (!next) {
                                    SovereignSuppressor.stop(context)
                                    SovereignSuppressor.setEnabled(context, false)
                                    sovereignEnabled = false
                                    MioToasterHolder.info("唯我独尊已关闭")
                                } else {
                                    scope.launch(Dispatchers.IO) {
                                        val ok = SovereignSuppressor.start(context)
                                        SovereignSuppressor.setEnabled(context, ok)
                                        withContext(Dispatchers.Main) {
                                            if (ok) {
                                                sovereignEnabled = true
                                                MioToasterHolder.success("唯我独尊已开启")
                                            } else {
                                                MioToasterHolder.error("启动失败：需要 ADB / Shizuku 通道")
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showQuarantineScreen = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.tertiaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Inventory2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("隔离区", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "持续压制已隔离应用，防止其运行",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showScriptsScreen = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Build,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("后台脚本", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "查看并停止所有保活脚本",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    item { Spacer(Modifier.height(24.dp)) }
    }

    // ---- 公告弹窗 ----
    if (showAnnouncementDialog) {
        var annTitle by remember { mutableStateOf("公告") }
        var annContent by remember { mutableStateOf("正在获取…") }
        var annVersion by remember { mutableStateOf<String?>(null) }
        var annDownload by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) {
                val data = runCatching {
                    mio.lock.kill.core.net.YunjuApi.fetchNotice()
                }.getOrNull()
                withContext(Dispatchers.Main) {
                    if (data == null || data.content.isBlank()) {
                        annTitle = "公告"
                        annContent = "暂时没有新公告"
                    } else {
                        annTitle = "公告 · " + (data.version.ifBlank { "最新" })
                        annContent = data.content
                        annVersion = data.version.ifBlank { null }
                        annDownload = data.downloadUrl.ifBlank { null }
                    }
                }
            }
        }

        mio.lock.kill.ui.common.dialog.MioAnnouncementDialog(
            title = annTitle,
            content = annContent,
            version = annVersion,
            onDismiss = { showAnnouncementDialog = false },
            onDownload = annDownload?.let { url ->
                {
                    mio.lock.kill.ui.md3.page.protect.component.PrivilegeLinks
                        .openUrl(context, url)
                    showAnnouncementDialog = false
                }
            }
        )
    }
    // ---- 检查更新结果 ----
    if (showUpdateDialog && updateInfo != null) {
        val info = updateInfo!!
        AlertDialog(
            onDismissRequest = { showUpdateDialog = false },
            title = {
                Text(
                    if (hasUpdate) "发现新版本 " + info.version else "检查更新",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!hasUpdate) {
                        Text(
                            "当前已是最新版本（${mio.lock.kill.BuildConfig.VERSION_NAME}）",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (info.updateLog.isNotBlank() && hasUpdate) {
                        Text(
                            info.updateLog,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 21.sp
                        )
                    }
                    if (hasUpdate && info.downloadUrl.isBlank()) {
                        Text(
                            "更新说明：暂无下载链接",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                if (hasUpdate && info.downloadUrl.isNotBlank()) {
                    TextButton(
                        onClick = {
                            mio.lock.kill.ui.md3.page.protect.component.PrivilegeLinks
                                .openUrl(context, info.downloadUrl)
                            showUpdateDialog = false
                        }
                    ) { Text("去下载") }
                } else {
                    TextButton(onClick = { showUpdateDialog = false }) { Text("知道了") }
                }
            }
        )
    }


    // ---- 拦截强度明细 ----
    if (showStrengthDetail) {
        AlertDialog(
            onDismissRequest = { showStrengthDetail = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("拦截强度明细", Modifier.weight(1f))
                    Text(
                        strength.total.toString() + " / " + strength.max,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            text = {
                Column(
                    Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    strength.items.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (item.achieved) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    if (item.achieved) item.description
                                    else item.action.ifBlank { item.description },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.achieved)
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.error
                                )
                            }
                            Text(
                                "+" + item.current + " / " + item.max,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (item.achieved) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item != strength.items.last()) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStrengthDetail = false }) { Text("知道了") }
            }
        )
    }

    // ---- 赞助（与首次进入共用同一个弹窗）----
    if (showSponsor) {
        MioSponsorPromptDialog(
            onDismiss = { showSponsor = false },
            onSponsor = {
                showSponsor = false
                showSponsorQr = true
            },
            onViewSponsors = {
                showSponsor = false
                showSponsorList = true
            }
        )
    }

    if (showSponsorQr) {
        mio.lock.kill.sponsor.SponsorDialog(onDismiss = { showSponsorQr = false })
    }

    if (showSponsorList) {
        mio.lock.kill.sponsor.SponsorListDialog(onDismiss = { showSponsorList = false })
    }


    if (showWhitelistDialog) {
        var showImportDialog by remember { mutableStateOf(false) }
        var showExportDialog by remember { mutableStateOf(false) }
        var exportText by remember { mutableStateOf("") }

        val multiSelectLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val data = result.data ?: return@rememberLauncherForActivityResult
                val pkgNames = data.getStringExtra(AppSelectorActivity.RESULT_PACKAGE_NAMES)
                if (!pkgNames.isNullOrEmpty()) {
                    val pkgs = pkgNames.split(",").filter { it.isNotEmpty() }
                    whitelistViewModel.add(pkgs)
                    MioToasterHolder.success("已添加 ${pkgs.size} 个应用")
                }
            }
        }

        WhitelistMultiSelectDialog(
            apps = whitelistApps,
            iconCache = iconCache,
            onRemoveBatch = { pkgs -> whitelistViewModel.removeBatch(pkgs) },
            onRemoveSingle = { pkg -> whitelistViewModel.remove(pkg) },
            onAddApps = {
                val intent = Intent(context, AppSelectorActivity::class.java)
                intent.putExtra(AppSelectorActivity.EXTRA_MODE, AppSelectorActivity.MODE_MULTI)
                multiSelectLauncher.launch(intent)
            },
            onImport = { showImportDialog = true },
            onExport = {
                exportText = whitelistApps.joinToString("\n") { it.packageName }
                showExportDialog = true
            },
            onDismiss = { showWhitelistDialog = false }
        )

        if (showImportDialog) {
            WhitelistImportDialog(
                onImport = { pkgs ->
                    if (pkgs.isNotEmpty()) {
                        whitelistViewModel.add(pkgs)
                        MioToasterHolder.success("已导入 ${pkgs.size} 个应用")
                    }
                    showImportDialog = false
                },
                onDismiss = { showImportDialog = false }
            )
        }

        if (showExportDialog) {
            WhitelistExportDialog(
                exportText = exportText,
                onDismiss = { showExportDialog = false }
            )
        }
    }

    if (editingNormal) {
        TriggerConfigDialogM3(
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
        TriggerConfigDialogM3(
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

    if (showWallpaperDialog) {
        WallpaperProtectDialog(
            hasProtectedWallpaper = autoState.hasProtectedWallpaper, isEnabled = autoState.wallpaperProtectEnabled,
            onWallpaperChanged = { autoProtectViewModel.refreshWallpaperStatus() },
            onToggle = { enabled ->
                val ok = autoProtectViewModel.toggleWallpaperProtect(enabled)
                if (!ok) MioToasterHolder.show("请先从相册添加并选择壁纸")
            },
            onDismiss = { showWallpaperDialog = false }
        )
    }

    if (showRecordDialog) {
        AutoProtectRecordDialog(
            records = autoState.records,
            onClear = {
                autoProtectViewModel.dispatch(AutoProtectAction.ClearRecords)
            },
            onDismiss = { showRecordDialog = false }
        )
    }

    accessibilityError?.let { err ->
        AccessibilityErrorDialog(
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WhitelistMultiSelectDialog(
    apps: List<WhitelistAppData>,
    iconCache: Map<String, ImageBitmap>,
    onRemoveBatch: (List<String>) -> Unit,
    onRemoveSingle: (String) -> Unit,
    onAddApps: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onDismiss: () -> Unit
) {
    val selectedPkgs = remember { mutableStateListOf<String>() }
    var searchQuery by remember { mutableStateOf("") }
    var isSelectionMode by remember { mutableStateOf(false) }

    val filteredApps = remember(apps, searchQuery) {
        if (searchQuery.isEmpty()) apps
        else apps.filter {
            it.appName.contains(searchQuery, ignoreCase = true) || it.packageName.contains(searchQuery, ignoreCase = true)
        }
    }

    LaunchedEffect(selectedPkgs.size) {
        if (selectedPkgs.isEmpty()) {
            isSelectionMode = false
        }
    }

    val allSelected = filteredApps.isNotEmpty() && selectedPkgs.containsAll(filteredApps.map { it.packageName })
    fun toggleSelectAll() {
        if (allSelected) {
            selectedPkgs.removeAll(filteredApps.map { it.packageName })
        } else {
            filteredApps.forEach { if (!selectedPkgs.contains(it.packageName)) selectedPkgs.add(it.packageName) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.9f).fillMaxHeight(0.8f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isSelectionMode) {
                        Text("已选 ${selectedPkgs.size} 项", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    } else {
                        Text("白名单管理", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isSelectionMode) {
                            TextButton(onClick = { toggleSelectAll() }) { Text(if (allSelected) "取消全选" else "全选") }
                        } else {
                            IconButton(onClick = onImport) { Icon(Icons.Outlined.Download, contentDescription = "导入", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            IconButton(onClick = onExport) { Icon(Icons.Outlined.Upload, contentDescription = "导出", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "关闭") }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text("搜索应用名或包名") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "搜索") },
                    singleLine = true
                )

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (filteredApps.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("暂无白名单应用", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val isSelected = selectedPkgs.contains(app.packageName)
                            Row(
                                modifier = Modifier.fillMaxWidth().combinedClickable(
                                    onClick = {
                                        if (isSelectionMode) {
                                            if (isSelected) selectedPkgs.remove(app.packageName)
                                            else selectedPkgs.add(app.packageName)
                                        }
                                    },
                                    onLongClick = {
                                        if (!isSelectionMode) {
                                            isSelectionMode = true
                                            selectedPkgs.add(app.packageName)
                                        }
                                    }
                                ).padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AnimatedVisibility(visible = isSelectionMode, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { if (it) selectedPkgs.add(app.packageName) else selectedPkgs.remove(app.packageName) },
                                        modifier = Modifier.scale(0.85f)
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    WhitelistItem(app = app, icon = iconCache[app.packageName], onRemove = { onRemoveSingle(app.packageName) })
                                }
                            }
                        }
                    }
                }

                if (isSelectionMode) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { selectedPkgs.clear(); isSelectionMode = false }, modifier = Modifier.weight(1f)) { Text("取消") }
                            Button(
                                onClick = {
                                    if (selectedPkgs.isNotEmpty()) {
                                        onRemoveBatch(selectedPkgs.toList())
                                        selectedPkgs.clear(); isSelectionMode = false; onDismiss()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) { Text("移除所选") }
                        }
                    }
                } else {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Button(onClick = onAddApps, modifier = Modifier.fillMaxWidth().padding(16.dp), contentPadding = PaddingValues(12.dp)) {
                            Icon(Icons.Filled.Add, contentDescription = "添加应用")
                            Spacer(Modifier.width(8.dp))
                            Text("添加应用至白名单")
                        }
                    }
                }
            }
        }
    }
}

/** 远端版本是否比本地新：纯数字按 versionCode，x.y.z 按点分比较 */
private fun isNewerVersion(remote: String): Boolean {
    val r = remote.trim()
    if (r.isEmpty()) return false
    r.toIntOrNull()?.let { return it > mio.lock.kill.BuildConfig.VERSION_CODE }
    return compareDotted(r, mio.lock.kill.BuildConfig.VERSION_NAME) > 0
}

private fun compareDotted(a: String, b: String): Int {
    val pa = splitVer(a)
    val pb = splitVer(b)
    val n = maxOf(pa.size, pb.size)
    for (i in 0 until n) {
        val x = pa.getOrElse(i) { 0 }
        val y = pb.getOrElse(i) { 0 }
        if (x != y) return x.compareTo(y)
    }
    return 0
}

private fun splitVer(v: String): List<Int> =
    v.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
