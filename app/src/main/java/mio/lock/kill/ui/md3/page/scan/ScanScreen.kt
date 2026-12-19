package mio.lock.kill.ui.md3.page.scan
import mio.lock.kill.ui.common.toast.MioToasterHolder

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.common.viewmodel.scan.ScanEvent
import mio.lock.kill.ui.common.viewmodel.scan.ScanResult
import mio.lock.kill.ui.common.viewmodel.scan.ScanViewAction
import mio.lock.kill.ui.common.viewmodel.scan.ScanViewModelHolder
import mio.lock.kill.ui.md3.page.scan.component.OverlayPermissionWarningCard
import mio.lock.kill.ui.md3.page.scan.component.VirusLibUpdateCard
import mio.lock.kill.ui.md3.page.scan.component.ScanHeader
import mio.lock.kill.ui.md3.page.scan.component.ScanModeChooser
import mio.lock.kill.ui.md3.page.scan.component.ScanProgressCard
import mio.lock.kill.ui.md3.page.scan.component.ScanScheduleCard
import mio.lock.kill.core.virus.ScanScheduleConfig
import mio.lock.kill.core.virus.ScanScheduler
import mio.lock.kill.ui.md3.page.scan.component.ScanResultItem
import mio.lock.kill.ui.md3.page.scan.component.ScanRealtimeSwitchCard
import mio.lock.kill.ui.md3.page.scan.component.ScanResultList
import mio.lock.kill.ui.md3.page.scan.component.ScanVirusDetailDialog
import mio.lock.kill.ui.md3.page.scan.component.ContributorCard
import mio.lock.kill.ui.md3.page.scan.component.ScanWhitelistCard
import mio.lock.kill.ui.md3.page.scan.component.ScanWhitelistDialog
import mio.lock.kill.ui.md3.page.scan.component.toContributors
import mio.lock.kill.core.virus.ScanWhitelist
import mio.lock.kill.core.virus.VirusRepository

private fun isAccessibilityEnabled(context: Context): Boolean {
    return try {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val list = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        list.any { it.resolveInfo.serviceInfo.packageName == context.packageName }
    } catch (e: Throwable) {
        false
    }
}

@Composable
fun ScanScreen(
    modifier: Modifier = Modifier,
    onOpenAppSelector: () -> Unit
) {
    val context = LocalContext.current
    val vm = remember { ScanViewModelHolder.init(context) }
    val state by vm.uiState.collectAsStateWithLifecycle()

    val schedulePrefs = remember { ScanScheduleConfig.load(context) }
    var scheduleEnabled by remember { mutableStateOf(schedulePrefs.enabled) }
    var scheduleInterval by remember { mutableIntStateOf(schedulePrefs.intervalMinutes) }
    val scope = rememberCoroutineScope()

    val prefs = remember(context) {
        context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)
    }
    val scanPrefs = remember(context) {
        context.getSharedPreferences("mio_scan_prefs", Context.MODE_PRIVATE)
    }

    var detailResult by remember { mutableStateOf<ScanResult?>(null) }
    var showScanWhitelist by remember { mutableStateOf(false) }
    // 规则随病毒库版本变化重新读取，避免首次组合时读到空库就再也不刷新
    val virusRules = remember(state.virusCount, state.keywordCount, state.packageCount, state.libUpdateTime) {
        VirusRepository.load(context)
    }
    val contributors = remember(virusRules) { virusRules.toContributors() }
    var whitelistCount by remember { mutableIntStateOf(ScanWhitelist.load(context).size) }

    var accessibilityEnabled by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    var hasOverlayPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context)
            else true
        )
    }
    var notificationKeepAlive by remember { mutableStateOf(prefs.getBoolean("notification_keep_alive", false)) }
    var floatingKeepAlive by remember { mutableStateOf(prefs.getBoolean("floating_keep_alive", false)) }
    var batteryOptIgnored by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vm.startScanService()
            vm.emitToast("实时扫描已开启")
        } else {
            vm.onAction(ScanViewAction.ToggleRealtime(false))
            vm.stopScanService()
            vm.emitToast("需要通知权限才能开启实时扫描")
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            accessibilityEnabled = isAccessibilityEnabled(context)
            hasOverlayPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                Settings.canDrawOverlays(context) else true
            notificationKeepAlive = prefs.getBoolean("notification_keep_alive", false)
            floatingKeepAlive = prefs.getBoolean("floating_keep_alive", false)
            batteryOptIgnored = try {
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                pm.isIgnoringBatteryOptimizations(context.packageName)
            } catch (e: Throwable) { false }
            delay(1000L)
        }
    }

    LaunchedEffect(Unit) {
        vm.autoUpdateIfNeeded()
        vm.events.collect { ev ->
            when (ev) {
                is ScanEvent.ShowVirusDetail -> detailResult = ev.result
                is ScanEvent.ShowRealtimeVirusAlert -> detailResult = ev.result
                is ScanEvent.ShowToast -> {
                    MioToasterHolder.show(ev.msg)
                }
                else -> Unit
            }
        }
    }

    val allReady = accessibilityEnabled && hasOverlayPermission &&
            notificationKeepAlive && floatingKeepAlive && batteryOptIgnored

    val onRealtimeToggle: (Boolean) -> Unit = { enabled ->
        if (enabled) {
            when {
                !allReady -> vm.emitToast("请先开启全部权限")
                else -> {
                    val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        androidx.core.content.ContextCompat.checkSelfPermission(
                            context, android.Manifest.permission.POST_NOTIFICATIONS
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    } else true

                    if (!notifGranted) {
                        vm.onAction(ScanViewAction.ToggleRealtime(true))
                        notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        vm.onAction(ScanViewAction.ToggleRealtime(true))
                        vm.startScanService()
                        vm.emitToast("实时扫描已开启")
                    }
                }
            }
        } else {
            vm.onAction(ScanViewAction.ToggleRealtime(false))
            vm.stopScanService()
            vm.emitToast("实时扫描已关闭")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!allReady) {
            item {
            OverlayPermissionWarningCard(
                accessibilityEnabled = accessibilityEnabled,
                overlayGranted = hasOverlayPermission,
                notificationKeepAlive = notificationKeepAlive,
                floatingKeepAlive = floatingKeepAlive,
                batteryOptIgnored = batteryOptIgnored,
                onAutoEnableAccessibility = {
                    scope.launch {
                        vm.emitToast("正在用 Shizuku 开启无障碍...")
                        val ok = withContext(Dispatchers.IO) {
                            try {
                                ShizukuCommandRunner.enableAccessibility()
                            } catch (e: Throwable) {
                                AppLogger.e("ScanScreen", "自动开无障碍失败: ${e.message}")
                                false
                            }
                        }
                        if (ok) {
                            vm.emitToast("无障碍已开启")
                            accessibilityEnabled = true
                        } else {
                            vm.emitToast("自动开启失败，请手动开启")
                        }
                    }
                },
                onManualEnableAccessibility = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (e: Throwable) {
                        vm.emitToast("打开无障碍设置失败：${e.message}")
                    }
                },
                onGrantOverlay = {
                    try {
                        context.startActivity(Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                    } catch (_: Throwable) {}
                },
                onOpenSettings = {
                    val intent = Intent("mio.lock.kill.action.GOTO_SETTINGS").apply {
                        setPackage(context.packageName)
                        putExtra("scroll_to", "keep_alive")
                    }
                    context.sendBroadcast(intent)
                },
                onGrantBatteryOpt = {
                    try {
                        context.startActivity(Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:${context.packageName}")
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                    } catch (_: Throwable) {}
                }
            )
        }
        }


        item {
            ScanHeader(
                virusCount = state.virusCount,
                keywordCount = state.keywordCount,
                packageCount = state.packageCount,
                libUpdateTime = state.libUpdateTime
            )
        }

        item {
            // 病毒库更新放在最显眼的位置
            VirusLibUpdateCard(
                isUpdating = state.isUpdatingLib,
                ruleCount = state.virusCount + state.keywordCount + state.packageCount,
                lastUpdatedAt = state.libUpdateTime,
                onUpdate = { vm.onAction(ScanViewAction.UpdateVirusLib) }
            )
        }

        item {
            ScanModeChooser(
                enabled = !state.isScanning,
                onFullScan = { vm.onAction(ScanViewAction.StartFullScan) },
                onAiAnalyze = {
                    mio.lock.kill.ui.md3.page.aianalyze.AiAnalyzeHubActivity.start(context)
                }
            )
        }

        item {
            ScanWhitelistCard(
                count = whitelistCount,
                onClick = { showScanWhitelist = true }
            )
        }

        if (contributors.isNotEmpty()) {
            item {
                ContributorCard(
                    contributors = contributors,
                    totalRules = virusRules.count { it.enabled }
                )
            }
        }

        if (state.isScanning) {
            item {
                ScanProgressCard(
                    progress = state.progress,
                    scannedCount = state.scannedCount,
                    totalCount = state.totalCount,
                    currentAppName = state.currentAppName,
                    onCancel = { vm.onAction(ScanViewAction.CancelScan) }
                )
            }
        }

        if (state.results.isNotEmpty()) {
            item {
                Text(
                    text = "发现 " + state.results.size + " 个可疑应用",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        items(
            items = state.results,
            key = { r -> r.packageName },
            contentType = { _ -> "scan_result" }
        ) { r ->
            ScanResultItem(
                result = r,
                onDetail = { vm.onAction(ScanViewAction.ViewDetail(r.packageName)) },
                onUninstall = { vm.onAction(ScanViewAction.UninstallApp(r.packageName)) },
                onForceUninstall = {
                    vm.onAction(ScanViewAction.ForceUninstall(r.packageName))
                },
                onIgnore = { vm.onAction(ScanViewAction.IgnoreResult(r.packageName)) },
                onWhitelist = {
                    vm.onAction(ScanViewAction.AddToWhitelist(r.packageName))
                    whitelistCount = ScanWhitelist.load(context).size
                }
            )
        }

        item {
            ScanRealtimeSwitchCard(
                realtimeOn = state.isRealtimeOn,
                autoUpdateOn = state.isAutoUpdateOn,
                overlayGranted = allReady,
                onRealtimeChange = onRealtimeToggle,
                onAutoUpdateChange = { vm.onAction(ScanViewAction.ToggleAutoUpdate(it)) }
            )
        }

        item {
            ScanScheduleCard(
                enabled = scheduleEnabled,
                intervalMinutes = scheduleInterval,
                lastScanAt = ScanScheduler.lastScanAt,
                onToggle = { on ->
                    scheduleEnabled = on
                    ScanScheduleConfig.save(
                        context,
                        ScanScheduleConfig(on, scheduleInterval)
                    )
                    if (on) ScanScheduler.restart(context) else ScanScheduler.stop()
                },
                onIntervalChange = { minutes ->
                    scheduleInterval = minutes
                    ScanScheduleConfig.save(
                        context,
                        ScanScheduleConfig(scheduleEnabled, minutes)
                    )
                    if (scheduleEnabled) ScanScheduler.restart(context)
                }
            )
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    detailResult?.let { r ->
        ScanVirusDetailDialog(result = r, onDismiss = { detailResult = null })
    }

    if (showScanWhitelist) {
        ScanWhitelistDialog(onDismiss = {
            showScanWhitelist = false
            whitelistCount = ScanWhitelist.load(context).size
        })
    }
}
