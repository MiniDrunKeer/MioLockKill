package mio.lock.kill.ui.common.viewmodel.scan

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.scan.ScanService
import mio.lock.kill.core.virus.ScanScheduleConfig
import mio.lock.kill.core.virus.ScanWhitelist
import mio.lock.kill.core.virus.ScanScheduler
import mio.lock.kill.core.virus.VirusDatabase
import mio.lock.kill.core.virus.VirusRepository
import mio.lock.kill.core.virus.VirusResultMapper
import mio.lock.kill.core.virus.VirusScanner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 扫描页 ViewModel。
 *
 * 数据来源为 [VirusDatabase] 三维匹配（包名 / 签名 / 名称关键词），
 * 结果通过 [VirusResultMapper] 适配成界面使用的 ScanResult。
 */
class ScanViewModel(
    private val appContext: Context
) : ViewModel() {

    companion object {
        private const val TAG = "ScanViewModel"
        private const val PREFS_NAME = "mio_scan_prefs"
        private const val KEY_REALTIME = "realtime_on"
        private const val KEY_AUTO_UPDATE = "auto_update_on"
    }

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ScanEvent>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    private var scanJob: Job? = null

    init {
        AppLogger.i(TAG, "init: 初始化 ScanViewModel")

        VirusDatabase.install(VirusRepository.load(appContext))

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val realtimeOn = prefs.getBoolean(KEY_REALTIME, false)
        val autoUpdateOn = prefs.getBoolean(KEY_AUTO_UPDATE, true)

        _uiState.value = _uiState.value.copy(
            virusCount = VirusDatabase.all.count { it.packageName.isNotBlank() },
            keywordCount = VirusDatabase.all.count { it.nameKeyword.isNotBlank() },
            packageCount = VirusDatabase.all.count { it.certHash.isNotBlank() },
            libUpdateTime = VirusRepository.updatedAt(appContext),
            lastUpdatedAt = VirusRepository.updatedAt(appContext),
            isLibLoaded = VirusDatabase.all.isNotEmpty(),
            isRealtimeOn = realtimeOn,
            isAutoUpdateOn = autoUpdateOn,
        )

        AppLogger.i(TAG, "init: 规则 " + VirusDatabase.all.size + " 条")

        if (realtimeOn) {
            AppLogger.i(TAG, "init: 恢复实时扫描服务")
            runCatching { ScanService.start(appContext) }
                .onFailure { AppLogger.e(TAG, "init: 启动失败 " + it.message) }
        }

        val schedule = ScanScheduleConfig.load(appContext)
        if (schedule.enabled) {
            AppLogger.i(TAG, "init: 恢复定时轮查，间隔 " + schedule.intervalMinutes + " 分钟")
            runCatching { ScanScheduler.start(appContext) }
                .onFailure { AppLogger.e(TAG, "init: 轮查启动失败 " + it.message) }
        }

        // 自动更新：启动时检查一次云端规则
        if (autoUpdateOn) {
            AppLogger.i(TAG, "init: 触发自动更新病毒库")
            autoUpdateIfNeeded()
        }
    }

    fun onAction(action: ScanViewAction) {
        when (action) {
            is ScanViewAction.StartFullScan -> startFullScan()
            is ScanViewAction.ScanSingleApp -> startSingleScan(action.packageName)
            is ScanViewAction.CancelScan -> cancelScan()
            is ScanViewAction.ToggleRealtime -> toggleRealtime(action.enabled)
            is ScanViewAction.ToggleAutoUpdate -> toggleAutoUpdate(action.enabled)
            is ScanViewAction.UpdateVirusLib -> updateVirusLib()
            is ScanViewAction.UninstallApp -> uninstallApp(action.packageName)
            is ScanViewAction.ForceUninstall -> forceUninstall(action.packageName)
            is ScanViewAction.IgnoreResult -> ignoreResult(action.packageName)
            is ScanViewAction.AddToWhitelist -> addToWhitelist(action.packageName)
            is ScanViewAction.ViewDetail -> viewDetail(action.packageName)
            is ScanViewAction.ClearResults -> clearResults()
        }
    }

    // ===== 扫描 =====

    private fun startFullScan() {
        if (scanJob?.isActive == true) return
        if (VirusDatabase.all.isEmpty()) {
            _events.tryEmit(ScanEvent.NoVirusLib)
            return
        }
        AppLogger.i(TAG, "startFullScan")

        scanJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isScanning = true, isCancelled = false, progress = 0,
                scannedCount = 0, totalCount = 0, currentAppName = "", results = emptyList()
            )

            val report = withContext(Dispatchers.IO) {
                VirusScanner.scanAll(appContext, includeSystem = false) { scanned, total, name ->
                    val percent = if (total <= 0) 0 else scanned * 100 / total
                    _uiState.value = _uiState.value.copy(
                        progress = percent,
                        scannedCount = scanned,
                        totalCount = total,
                        currentAppName = name
                    )
                }
            }

            val mapped = withContext(Dispatchers.IO) {
                VirusResultMapper.toScanResults(appContext, report.hits)
            }

            _uiState.value = _uiState.value.copy(
                isScanning = false,
                hasScannedOnce = true,
                currentAppName = "",
                progress = 100,
                scannedCount = report.scannedApps,
                totalCount = report.totalApps,
                results = mapped
            )
            AppLogger.i(TAG, "startFullScan 完成：扫描 " + report.scannedApps + " 命中 " + mapped.size)
        }
    }

    private fun startSingleScan(packageName: String) {
        if (scanJob?.isActive == true) return
        AppLogger.i(TAG, "startSingleScan: $packageName")

        scanJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isScanning = true, isCancelled = false, progress = 0,
                scannedCount = 0, totalCount = 1, currentAppName = packageName, results = emptyList()
            )

            val results = withContext(Dispatchers.IO) {
                val hit = VirusScanner.check(appContext, packageName)
                if (hit == null) emptyList()
                else listOf(VirusResultMapper.toScanResult(appContext, hit))
            }

            _uiState.value = _uiState.value.copy(
                isScanning = false, progress = 100, scannedCount = 1,
                hasScannedOnce = true, currentAppName = "", results = results
            )
        }
    }

    private fun cancelScan() {
        if (scanJob?.isActive == true) {
            AppLogger.i(TAG, "cancelScan")
            _uiState.value = _uiState.value.copy(isCancelled = true)
            scanJob?.cancel()
            _uiState.value = _uiState.value.copy(isScanning = false)
            _events.tryEmit(ScanEvent.ShowToast("已取消扫描"))
        }
    }

    private fun ignoreResult(packageName: String) {
        VirusRepository.ignore(appContext, packageName)
        _uiState.value = _uiState.value.copy(
            results = _uiState.value.results.filterNot { it.packageName == packageName }
        )
    }

    /** 加入扫描白名单：独立存储，扫描时跳过，并立即从结果列表移除 */
    private fun addToWhitelist(packageName: String) {
        val r = _uiState.value.results.firstOrNull { it.packageName == packageName }
        ScanWhitelist.add(
            appContext,
            ScanWhitelist.Item(
                packageName = packageName,
                appName = r?.appName.orEmpty(),
                source = "scan",
                level = r?.level ?: 0,
                note = r?.matchedViruses?.firstOrNull()?.virusName.orEmpty()
            )
        )
        _uiState.value = _uiState.value.copy(
            results = _uiState.value.results.filterNot { it.packageName == packageName }
        )
        _events.tryEmit(ScanEvent.ShowToast("已加入扫描白名单"))
    }

    private fun viewDetail(packageName: String) {
        val r = _uiState.value.results.firstOrNull { it.packageName == packageName } ?: return
        _events.tryEmit(ScanEvent.ShowVirusDetail(r))
    }

    private fun clearResults() {
        _uiState.value = _uiState.value.copy(
            results = emptyList(), hasScannedOnce = false,
            progress = 0, scannedCount = 0, totalCount = 0
        )
    }

    private fun uninstallApp(packageName: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_DELETE).apply {
                data = android.net.Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }.onFailure {
            _events.tryEmit(ScanEvent.ShowToast("无法卸载：" + it.message))
        }
    }

    private fun forceUninstall(packageName: String) {
        viewModelScope.launch {
            AppLogger.i(TAG, "forceUninstall: $packageName")
            _events.tryEmit(ScanEvent.ShowToast("正在强力卸载..."))

            val ok = withContext(Dispatchers.IO) {
                mio.lock.kill.core.virus.VirusActions.forceUninstall(appContext, packageName)
            }

            if (ok) {
                _events.tryEmit(ScanEvent.ShowToast("强力卸载已执行"))
                ignoreResult(packageName)
            } else {
                _events.tryEmit(ScanEvent.ShowToast("强力卸载失败，请检查 Shizuku 或 Root 权限"))
            }
        }
    }

    // ===== 开关 =====

    private fun toggleRealtime(enabled: Boolean) {
        AppLogger.i(TAG, "toggleRealtime: $enabled")
        _uiState.value = _uiState.value.copy(isRealtimeOn = enabled)
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_REALTIME, enabled).apply()
    }

    fun startScanService() {
        runCatching { ScanService.start(appContext) }
            .onFailure { AppLogger.e(TAG, "startScanService: 失败 " + it.message) }
    }

    fun stopScanService() {
        runCatching { ScanService.stop(appContext) }
            .onFailure { AppLogger.e(TAG, "stopScanService: 失败 " + it.message) }
    }

    private fun toggleAutoUpdate(enabled: Boolean) {
        AppLogger.i(TAG, "toggleAutoUpdate: $enabled")
        _uiState.value = _uiState.value.copy(isAutoUpdateOn = enabled)
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_UPDATE, enabled).apply()
    }

    // ===== 病毒库更新 =====

    fun updateVirusLib() {
        if (_uiState.value.isUpdatingLib) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isUpdatingLib = true)
            val result = VirusRepository.syncRemote(appContext)
            when (result) {
                is VirusRepository.SyncResult.AlreadyLatest -> {
                    _uiState.value = _uiState.value.copy(
                        libUpdateTime = VirusRepository.updatedAt(appContext),
                        isLibLoaded = true
                    )
                    _events.tryEmit(ScanEvent.LibAlreadyLatest)
                }
                is VirusRepository.SyncResult.Updated -> {
                    refreshLibStats()
                    val timeStr = java.text.SimpleDateFormat(
                        "yyyy-MM-dd HH:mm", java.util.Locale.getDefault()
                    ).format(java.util.Date(VirusRepository.updatedAt(appContext)))
                    _events.tryEmit(ScanEvent.LibUpdated(timeStr))
                }
                is VirusRepository.SyncResult.Failed -> {
                    if (VirusDatabase.all.isEmpty()) {
                        _events.tryEmit(ScanEvent.NoVirusLib)
                    } else {
                        _events.tryEmit(ScanEvent.LibUpdateFailed(result.msg))
                    }
                }
            }
            _uiState.value = _uiState.value.copy(isUpdatingLib = false)
        }
    }

    private fun refreshLibStats() {
        _uiState.value = _uiState.value.copy(
            virusCount = VirusDatabase.all.count { it.packageName.isNotBlank() },
            keywordCount = VirusDatabase.all.count { it.nameKeyword.isNotBlank() },
            packageCount = VirusDatabase.all.count { it.certHash.isNotBlank() },
            libUpdateTime = VirusRepository.updatedAt(appContext),
            lastUpdatedAt = VirusRepository.updatedAt(appContext),
            isLibLoaded = VirusDatabase.all.isNotEmpty()
        )
    }

    fun autoUpdateIfNeeded() {
        if (!_uiState.value.isAutoUpdateOn) return
        if (_uiState.value.isUpdatingLib) return
        updateVirusLib()
    }

    fun emitRealtimeVirusAlert(result: ScanResult) {
        _events.tryEmit(ScanEvent.ShowRealtimeVirusAlert(result))
    }

    fun emitToast(msg: String) {
        _events.tryEmit(ScanEvent.ShowToast(msg))
    }

    override fun onCleared() {
        super.onCleared()
        scanJob?.cancel()
        scanJob = null
    }
}
