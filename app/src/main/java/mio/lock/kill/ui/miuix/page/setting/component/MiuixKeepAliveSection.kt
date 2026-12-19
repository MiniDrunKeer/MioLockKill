package mio.lock.kill.ui.miuix.page.setting.component
import mio.lock.kill.ui.common.toast.MioToasterHolder

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import mio.lock.kill.BaseActivity
import mio.lock.kill.KeepAliveService
import top.yukonga.miuix.kmp.basic.Card

@Composable
fun MiuixKeepAliveSection() {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)
    }

    var notificationKeepAlive by remember {
        mutableStateOf(prefs.getBoolean("notification_keep_alive", false))
    }
    var floatingKeepAlive by remember {
        mutableStateOf(prefs.getBoolean("floating_keep_alive", false))
    }
    var hideFromRecents by remember {
        mutableStateOf(prefs.getBoolean("hide_from_recents", false))
    }

    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp),
        insideMargin = PaddingValues(0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MiuixSwitchRow(
                icon = Icons.Outlined.Notifications,
                title = "通知栏保活",
                description = "显示常驻通知",
                checked = notificationKeepAlive,
                onCheckedChange = { enabled ->
                    notificationKeepAlive = enabled
                    prefs.edit().putBoolean("notification_keep_alive", enabled).apply()
                    val intent = Intent(context, KeepAliveService::class.java)
                    intent.action = if (enabled) "START_NOTIFICATION_KEEP_ALIVE"
                    else "STOP_NOTIFICATION_KEEP_ALIVE"
                    context.startService(intent)
                }
            )

            MiuixSwitchRow(
                icon = Icons.Outlined.Layers,
                title = "悬浮窗保活",
                description = "显示悬浮窗",
                checked = floatingKeepAlive,
                onCheckedChange = { enabled ->
                    if (enabled && !Settings.canDrawOverlays(context)) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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

            // ★ 隐藏后台任务卡片
            MiuixSwitchRow(
                icon = Icons.Outlined.VisibilityOff,
                title = "隐藏后台任务卡片",
                description = "从最近任务列表中隐藏，防止被一键清理（重启 App 后完全生效）",
                checked = hideFromRecents,
                onCheckedChange = { enabled ->
                    hideFromRecents = enabled
                    prefs.edit().putBoolean("hide_from_recents", enabled).apply()
                    (context as? BaseActivity)?.applyHideFromRecents()
                    MioToasterHolder.show(
                        if (enabled) "已隐藏，返回桌面后不再显示卡片"
                        else "已恢复显示"
                    )
                }
            )

            MiuixCardClickable(
                icon = Icons.Outlined.BatterySaver,
                title = "关闭电池优化",
                summary = "防止系统限制后台",
                onClick = {
                    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                    if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        intent.data = Uri.parse("package:${context.packageName}")
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    }
                }
            )
        }
    }
}
