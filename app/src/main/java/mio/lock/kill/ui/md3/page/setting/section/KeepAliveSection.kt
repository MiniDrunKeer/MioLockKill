package mio.lock.kill.ui.md3.page.setting.section
import mio.lock.kill.ui.common.toast.MioToasterHolder

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import mio.lock.kill.KeepAliveService
import mio.lock.kill.ui.md3.page.setting.component.ItemPosition
import mio.lock.kill.ui.md3.page.setting.component.SettingsGroup
import mio.lock.kill.ui.md3.page.setting.component.SettingsItem
import mio.lock.kill.ui.md3.page.setting.component.SettingsSwitchItem

@Composable
fun KeepAliveSection(highlight: Boolean = false) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)
    }

    var notificationKeepAlive by remember { mutableStateOf(prefs.getBoolean("notification_keep_alive", false)) }
    var floatingKeepAlive by remember { mutableStateOf(prefs.getBoolean("floating_keep_alive", false)) }
    var hideFromRecents by remember { mutableStateOf(prefs.getBoolean("hide_from_recents", false)) }

    val highlightBg = if (highlight) MaterialTheme.colorScheme.primaryContainer else Color.Transparent

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(highlightBg)
    ) {
        SettingsGroup(title = "保活功能") {
            SettingsSwitchItem(
                icon = Icons.Outlined.Notifications,
                title = "通知栏保活",
                description = "显示常驻通知",
                checked = notificationKeepAlive,
                position = ItemPosition.First,
                onCheckedChange = { enabled ->
                    notificationKeepAlive = enabled
                    prefs.edit().putBoolean("notification_keep_alive", enabled).apply()
                    val intent = Intent(context, KeepAliveService::class.java)
                    intent.action = if (enabled) "START_NOTIFICATION_KEEP_ALIVE"
                    else "STOP_NOTIFICATION_KEEP_ALIVE"
                    context.startService(intent)
                }
            )

            SettingsSwitchItem(
                icon = Icons.Outlined.Layers,
                title = "悬浮窗保活",
                description = "显示悬浮窗",
                checked = floatingKeepAlive,
                position = ItemPosition.Middle,
                onCheckedChange = { enabled ->
                    if (enabled && !Settings.canDrawOverlays(context)) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        context.startActivity(intent)
                    } else {
                        floatingKeepAlive = enabled
                        prefs.edit().putBoolean("floating_keep_alive", enabled).apply()
                        val intent = Intent(context, KeepAliveService::class.java)
                        intent.action = if (enabled) "START_FLOATING_KEEP_ALIVE"
                        else "STOP_FLOATING_KEEP_ALIVE"
                        context.startService(intent)
                    }
                }
            )

            SettingsSwitchItem(
                icon = Icons.Outlined.VisibilityOff,
                title = "隐藏后台任务卡片",
                description = "从最近任务列表中隐藏，防止被一键清理（重启 App 后完全生效）",
                checked = hideFromRecents,
                position = ItemPosition.Middle,
                onCheckedChange = { enabled ->
                    hideFromRecents = enabled
                    prefs.edit().putBoolean("hide_from_recents", enabled).apply()
                    (context as? mio.lock.kill.BaseActivity)?.applyHideFromRecents()
                    MioToasterHolder.show(
                        if (enabled) "已隐藏，返回桌面后不再显示卡片"
                        else "已恢复显示"
                    )
                }
            )

            SettingsItem(
                icon = Icons.Outlined.BatterySaver,
                title = "关闭电池优化",
                description = "防止系统限制后台",
                position = ItemPosition.Last,
                onClick = {
                    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                    if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    }
                }
            )
        }
    }
}
