package mio.lock.kill.ui.common.viewmodel.selector

data class AppInfo(
    val packageName: String,
    val appName: String,
    val isSystem: Boolean,
    val installTime: Long
)