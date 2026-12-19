package dev.stellar.hijack

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.ui.ThemeManager
import mio.lock.kill.ui.ThemeMode
import mio.lock.kill.ui.common.theme.rememberAppColorScheme

class AuthListActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val themeSettings by ThemeManager.settings.collectAsState()
            val isDark = when (themeSettings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            MaterialTheme(colorScheme = rememberAppColorScheme(themeSettings, isDark)) {
                val viewModel: HomeViewModel = viewModel()
                // 点击时无需处理详情，直接展示列表
                AuthScreen(viewModel) { }
            }
        }
    }
}
