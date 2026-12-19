package mio.lock.kill.ui.common.viewmodel.scan

/**
 * 扫描页 UI 状态。
 *
 * 扫描行为（弹窗/处置方式）已移交给拦截悬浮窗，由用户在弹窗内决定，
 * 这里不再保留相关配置。
 */
data class ScanUiState(
    val isScanning: Boolean = false,
    val isCancelled: Boolean = false,
    val isRealtimeOn: Boolean = false,
    val isAutoUpdateOn: Boolean = true,
    val progress: Int = 0,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val currentAppName: String = "",
    val results: List<ScanResult> = emptyList(),
    val virusCount: Int = 0,
    val keywordCount: Int = 0,
    val packageCount: Int = 0,
    val libUpdateTime: Long = 0L,
    val lastUpdatedAt: Long = 0L,
    val isUpdatingLib: Boolean = false,
    val isLibLoaded: Boolean = false,
    val hasScannedOnce: Boolean = false
)
