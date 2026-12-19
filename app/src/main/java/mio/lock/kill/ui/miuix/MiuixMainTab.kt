package mio.lock.kill.ui.miuix

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.ui.graphics.vector.ImageVector

enum class MiuixMainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    PROTECT("防护", Icons.Filled.Shield, Icons.Outlined.Shield),
    SCAN("扫描", Icons.Filled.BugReport, Icons.Outlined.BugReport),
    SETTINGS("设置", Icons.Filled.Settings, Icons.Outlined.Settings)
}