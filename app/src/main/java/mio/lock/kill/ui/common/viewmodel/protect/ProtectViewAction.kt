package mio.lock.kill.ui.common.viewmodel.protect

sealed interface ProtectViewAction {
    data object OpenSettings : ProtectViewAction
    data object SelectApp : ProtectViewAction
    data object OpenApp : ProtectViewAction
    data class UpdatePackage(val packageName: String) : ProtectViewAction
    data class ToggleFullProtection(val enabled: Boolean) : ProtectViewAction
    data object ToggleProtection : ProtectViewAction
    data object EnableKeepAlive : ProtectViewAction
    data object DisableKeepAlive : ProtectViewAction
    data object AddToWhitelist : ProtectViewAction
    data class RemoveFromWhitelist(val packageName: String) : ProtectViewAction
    data class ExportWhitelist(val text: String) : ProtectViewAction
    data class ImportWhitelist(val text: String) : ProtectViewAction
    data object CopyQQGroup : ProtectViewAction
    data object JoinQQGroup : ProtectViewAction
    data object DismissResult : ProtectViewAction
    data class SetAuthMode(val mode: String) : ProtectViewAction   // ★ 新增
}