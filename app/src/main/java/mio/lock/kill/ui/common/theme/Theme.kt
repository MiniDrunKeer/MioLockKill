package mio.lock.kill.ui.common.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mio.lock.kill.ui.ThemeManager
import mio.lock.kill.ui.ThemeMode

@Composable
fun MioLockKillTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val themeSettings by ThemeManager.settings.collectAsStateWithLifecycle()

    val isDark = when (themeSettings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> darkTheme
    }

    val colorScheme = rememberAppColorScheme(themeSettings, isDark)

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
