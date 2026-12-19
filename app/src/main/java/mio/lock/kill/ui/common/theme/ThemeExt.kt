package mio.lock.kill.ui.common.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import mio.lock.kill.ui.ThemeManager
import mio.lock.kill.ui.ThemeMode

/**
 * 判断当前是否暗色主题（跟 App 设置绑定，而非系统）
 * 逻辑对齐 KernelSU 的 isInDarkTheme()
 */
@Composable
fun isInDarkTheme(): Boolean {
    val mode = ThemeManager.settings.value.themeMode
    return when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
}