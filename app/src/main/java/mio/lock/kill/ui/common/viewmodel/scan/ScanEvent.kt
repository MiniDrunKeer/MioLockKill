package mio.lock.kill.ui.common.viewmodel.scan

/**
 * 扫描页一次性事件（Toast、Dialog）。
 * UI 侧用 LaunchedEffect collect。
 */
sealed interface ScanEvent {

    /** 显示 Toast */
    data class ShowToast(val msg: String) : ScanEvent

    /** 显示病毒详情弹窗 */
    data class ShowVirusDetail(val result: ScanResult) : ScanEvent

    /** 实时扫描扫到病毒，弹窗提示 */
    data class ShowRealtimeVirusAlert(val result: ScanResult) : ScanEvent

    /** 病毒库已是最新版 */
    data object LibAlreadyLatest : ScanEvent

    /** 病毒库更新成功 */
    data class LibUpdated(val version: String) : ScanEvent

    /** 病毒库更新失败 */
    data class LibUpdateFailed(val msg: String) : ScanEvent

    /** 无病毒库可用（既无缓存，更新也失败） */
    data object NoVirusLib : ScanEvent
}