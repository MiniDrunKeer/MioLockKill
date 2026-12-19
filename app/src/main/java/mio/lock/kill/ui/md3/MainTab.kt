package mio.lock.kill.ui.md3

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.ui.graphics.vector.ImageVector

enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    Protect("防护", Icons.Filled.Shield, Icons.Outlined.Shield),
    Scan("扫描", Icons.Filled.BugReport, Icons.Outlined.BugReport),
    Kernel("工具", Icons.Filled.Build, Icons.Outlined.Build), // 这里已改好
    Settings("设置", Icons.Filled.Settings, Icons.Outlined.Settings)
}