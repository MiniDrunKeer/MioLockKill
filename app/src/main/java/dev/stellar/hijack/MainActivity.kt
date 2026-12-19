package dev.stellar.hijack

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.ui.ThemeManager
import mio.lock.kill.ui.ThemeMode
import mio.lock.kill.ui.common.theme.rememberAppColorScheme

class MainActivity : ComponentActivity() {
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
                MainNavigation()
            }
        }
    }
}

@Composable
fun MainNavigation() {
    var currentTab by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val viewModel: HomeViewModel = viewModel()
    val onToast: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }

    var selectedAppForAction by remember { mutableStateOf<AppItem?>(null) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = currentTab == 0, onClick = { currentTab = 0 }, icon = { Icon(Icons.Outlined.Home, null) }, label = { Text("主页") })
                NavigationBarItem(selected = currentTab == 1, onClick = { currentTab = 1 }, icon = { Icon(Icons.Outlined.Security, null) }, label = { Text("授权") })
                NavigationBarItem(selected = currentTab == 2, onClick = { currentTab = 2 }, icon = { Icon(Icons.Outlined.Settings, null) }, label = { Text("设置") })
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (currentTab) {
                0 -> HomeScreen(viewModel, onToast)
                1 -> AuthScreen(viewModel) { selectedAppForAction = it }
                2 -> SettingsScreen()
            }
        }
    }

    if (selectedAppForAction != null) {
        val app = selectedAppForAction!!
        AlertDialog(
            onDismissRequest = { selectedAppForAction = null },
            title = { Text(app.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("包名: ${app.info.packageName}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    listOf("允许", "拒绝", "待询问").forEachIndexed { index, text ->
                        val flagValue = when(index) { 0 -> 1; 1 -> 2; else -> 0 }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.updateAppFlag(app, flagValue); selectedAppForAction = null }
                                .background(if (app.state == flagValue) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = app.state == flagValue, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(text)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedAppForAction = null }) { Text("关闭") } }
        )
    }
}
