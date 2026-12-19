package mio.lock.kill.ui.common.viewmodel.scan

/**
 * 扫描页用户动作。
 * UI 侧 onAction(...) 直接转发给 ViewModel。
 */
sealed interface ScanViewAction {

    /** 开始全盘扫描 */
    data object StartFullScan : ScanViewAction

    /** 扫描单个 App */
    data class ScanSingleApp(val packageName: String) : ScanViewAction

    /** 取消扫描 */
    data object CancelScan : ScanViewAction

    /** 切换实时扫描开关 */
    data class ToggleRealtime(val enabled: Boolean) : ScanViewAction

    /** 切换自动更新开关 */
    data class ToggleAutoUpdate(val enabled: Boolean) : ScanViewAction

    /** 手动更新病毒库 */
    data object UpdateVirusLib : ScanViewAction

    /** 卸载可疑 App */
    data class UninstallApp(val packageName: String) : ScanViewAction

    /** 强力卸载（先冻结再卸载） */
    data class ForceUninstall(val packageName: String) : ScanViewAction

    /** 忽略某条结果（从结果列表移除） */
    data class IgnoreResult(val packageName: String) : ScanViewAction

    /** 加入扫描白名单（独立于防护白名单），并移出当前结果 */
    data class AddToWhitelist(val packageName: String) : ScanViewAction

    /** 查看某条结果的详情 */
    data class ViewDetail(val packageName: String) : ScanViewAction

    /** 清空扫描结果 */
    data object ClearResults : ScanViewAction

}
