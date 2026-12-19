package mio.lock.kill.ui.common.viewmodel.protect

data class WhitelistApp(
    val packageName: String,
    val appName: String,
    val isBuiltin: Boolean = false
)