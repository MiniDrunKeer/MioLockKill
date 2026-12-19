package mio.lock.kill.ui.common.viewmodel.protect

sealed interface ProtectEvent {
    data object OpenSettings : ProtectEvent
    data object SelectApp : ProtectEvent
    data object OpenApp : ProtectEvent
    data object AddToWhitelist : ProtectEvent
    data object CopyQQGroup : ProtectEvent
    data object JoinQQGroup : ProtectEvent
    data class ShowToast(
        val message: String,
        val type: com.dokar.sonner.ToastType = com.dokar.sonner.ToastType.Normal
    ) : ProtectEvent
    data class ShowProtectionResult(val success: Boolean, val message: String) : ProtectEvent
    data class ShowAccessibilityFailed(val reason: String) : ProtectEvent
}
