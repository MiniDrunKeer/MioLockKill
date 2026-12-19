package mio.lock.kill.ui.common.viewmodel.protect

data class ProtectUiState(
    val authMode: String = "None",
    val preferredAuthMode: String = "shizuku",   // ★ 新增：用户偏好
    val protectMode: String = "普通拦截",
    val packageName: String = "",
    val isFullProtection: Boolean = false,
    val isProtectionActive: Boolean = false,
    val serviceConnected: Boolean = false,
    val isStartingProtection: Boolean = false,
    val isEnablingAccessibility: Boolean = false,
    val whitelist: List<WhitelistApp> = emptyList(),
    val showFullProtectionResult: Boolean = false,
    val fullProtectionSuccess: Boolean = false,
    val fullProtectionCount: Int = 0,
    val keepAliveEnabled: Boolean = false
)