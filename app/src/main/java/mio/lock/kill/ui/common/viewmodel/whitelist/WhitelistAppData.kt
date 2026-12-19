package mio.lock.kill.ui.common.viewmodel.whitelist

data class WhitelistAppData(
    val packageName: String,
    val appName: String,
    val isBuiltin: Boolean = false
)