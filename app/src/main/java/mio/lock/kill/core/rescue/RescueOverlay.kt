package mio.lock.kill.core.rescue

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.core.quarantine.QuarantineStore
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

object RescueOverlay {

    private const val TAG = "RescueOverlay"

    private var currentView: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var wm: WindowManager? = null
    private val handler = Handler(Looper.getMainLooper())

    private class OverlayOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
        private val reg = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = reg
        private val store = ViewModelStore()
        override val viewModelStore: ViewModelStore get() = store
        private val ctrl = SavedStateRegistryController.create(this)
        override val savedStateRegistry: SavedStateRegistry get() = ctrl.savedStateRegistry
        fun start() {
            ctrl.performRestore(null)
            reg.currentState = Lifecycle.State.CREATED
            reg.currentState = Lifecycle.State.RESUMED
        }
        fun destroy() {
            reg.currentState = Lifecycle.State.DESTROYED
            store.clear()
        }
    }

    fun show(context: Context) {
        // 抢占无障碍：把其他应用的无障碍踢出列表，让它们的遮挡层失效
        val claimed = AccessibilityGuard.start(context)
        AppLogger.i(TAG, "无障碍抢占: $claimed")

        if (currentView != null) {
            AppLogger.w(TAG, "已有救援悬浮窗")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            AppLogger.w(TAG, "无悬浮窗权限")
            return
        }
        handler.post {
            try {
                val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm = windowManager

                @Suppress("DEPRECATION")
                val type = WindowManager.LayoutParams.TYPE_SYSTEM_ALERT

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    type,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                    PixelFormat.TRANSLUCENT
                ).apply { gravity = Gravity.BOTTOM }

                val o = OverlayOwner().also { it.start(); owner = it }

                lateinit var view: ComposeView
                view = ComposeView(context).apply {
                    setViewTreeLifecycleOwner(o)
                    setViewTreeViewModelStoreOwner(o)
                    setViewTreeSavedStateRegistryOwner(o)
                    setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                    setContent {
                        MaterialTheme {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 3.dp,
                                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                            ) {
                                RescueContent(
                                    context = context,
                                    onDismiss = {
                                        currentView = null
                                        wm = null
                                        owner?.destroy()
                                        owner = null
                                        try { windowManager.removeView(view) } catch (_: Exception) {}
                                    }
                                )
                            }
                        }
                    }
                }

                windowManager.addView(view, params)
                currentView = view
                AppLogger.i(TAG, "救援悬浮窗已显示")
            } catch (e: Exception) {
                AppLogger.e(TAG, "显示失败: ${e.message}")
                currentView = null
                wm = null
                owner?.destroy()
                owner = null
            }
        }
    }

    fun dismiss() {
        // 停止无障碍守护并还原原始列表
        AccessibilityGuard.stop()

        handler.post {
            val view = currentView
            val manager = wm
            currentView = null
            wm = null
            owner?.destroy()
            owner = null
            if (view != null && manager != null) {
                try { manager.removeView(view) } catch (_: Exception) {}
            }
        }
    }

    @Composable
    private fun RescueContent(context: Context, onDismiss: () -> Unit) {
        var foregroundPkg by remember { mutableStateOf<String?>(null) }
        var foregroundLabel by remember { mutableStateOf("") }
        var showPicker by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            val fg = try {
                MyAccessibilityService.getInstance()?.currentForegroundPackageV2
            } catch (e: Exception) { null }
            foregroundPkg = if (fg.isNullOrEmpty()) null else fg
            if (fg != null && fg.isNotEmpty()) {
                foregroundLabel = try {
                    val pm = context.packageManager
                    pm.getApplicationLabel(pm.getApplicationInfo(fg, 0)).toString()
                } catch (e: Exception) { fg }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.error),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Shield, null, tint = MaterialTheme.colorScheme.onError, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("救援模式", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer)
                        Text("音量上键×5 已触发", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f))
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }

            val fgPkg = foregroundPkg
            val fgLabel = foregroundLabel

            if (fgPkg != null && !showPicker) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text("当前前台应用", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text(fgLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(fgPkg, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                busy = true
                                Thread {
                                    deleteApp(context, fgPkg)
                                    busy = false
                                    onDismiss()
                                }.start()
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        ) {
                            Icon(Icons.Outlined.Delete, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("删除前台应用")
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                busy = true
                                Thread {
                                    quarantineApp(context, fgPkg, fgLabel)
                                    busy = false
                                }.start()
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Outlined.Inventory2, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("移入隔离区")
                        }
                    }
                }
            } else if (!showPicker) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Apps, null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("未检测到前台应用", style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (showPicker) {
                RescueAppPicker(context = context, onDismiss = onDismiss)
            } else {
                OutlinedButton(
                    onClick = { showPicker = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.Apps, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("选择其他应用")
                }
            }
        }
    }

    @Composable
    private fun RescueAppPicker(context: Context, onDismiss: () -> Unit) {
        var apps by remember { mutableStateOf<List<Triple<String, String, Boolean>>>(emptyList()) }
        LaunchedEffect(Unit) {
            val pm = context.packageManager
            val self = context.packageName
            val fg = try { MyAccessibilityService.getInstance()?.currentForegroundPackageV2 } catch (e: Exception) { null }
            val list = mutableListOf<Triple<String, String, Boolean>>()
            for (info in pm.getInstalledApplications(0)) {
                if (info.packageName == self) continue
                if ((info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) continue
                val label = try { pm.getApplicationLabel(info).toString() } catch (e: Exception) { info.packageName }
                list.add(Triple(info.packageName, label, info.packageName == fg))
            }
            apps = list.sortedWith(compareByDescending<Triple<String, String, Boolean>> { it.third }.thenBy { it.second })
        }

        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("选择应用", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("取消") }
            }
            LazyColumn(
                modifier = Modifier.heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(apps, key = { it.first }) { item ->
                    val pkg = item.first
                    val label = item.second
                    val isFg = item.third
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            Thread {
                                deleteApp(context, pkg)
                            }.start()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isFg) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    if (isFg) {
                                        Spacer(Modifier.width(6.dp))
                                        Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.primary) {
                                            Text("前台", modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                fontSize = 9.sp, color = MaterialTheme.colorScheme.onPrimary)
                                        }
                                    }
                                }
                                Text(pkg, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    private fun revokePermissions(pkg: String) {
        val cmd = "S=\$(settings get secure enabled_accessibility_services); " +
                "case \"\$S\" in null) S=;; esac; N=; IFS=':'; for x in \$S; do " +
                "case \"\$x\" in $pkg/*) ;; *) [ -n \"\$x\" ] && N=\"\${N:+\$N:}\$x\";; esac; " +
                "done; unset IFS; settings put secure enabled_accessibility_services \"\$N\"; " +
                "if [ -z \"\$N\" ]; then settings put secure accessibility_enabled 0; fi; " +
                "appops set $pkg SYSTEM_ALERT_WINDOW deny 2>/dev/null; " +
                "appops set $pkg OP_SYSTEM_ALERT_WINDOW deny 2>/dev/null; true"
        ShizukuCommandRunner.execute(cmd)
    }

    private fun deleteApp(context: Context, pkg: String) {
        try {
            revokePermissions(pkg)
            ShizukuCommandRunner.execute("pm disable-user --user 0 $pkg")
            ShizukuCommandRunner.execute("am force-stop $pkg")
            var ok = false
            for (i in 0 until 3) {
                val r = ShizukuCommandRunner.execute("pm uninstall --user 0 $pkg")
                if (r?.lowercase()?.contains("success") == true) { ok = true; break }
                Thread.sleep(300)
            }
            if (!ok) {
                val r2 = ShizukuCommandRunner.execute("pm uninstall $pkg")
                ok = r2?.lowercase()?.contains("success") == true
            }
            AppLogger.i(TAG, "删除 $pkg 结果: $ok")
        } catch (e: Exception) {
            AppLogger.e(TAG, "删除异常: ${e.message}")
        }
    }

    private fun quarantineApp(context: Context, pkg: String, label: String) {
        try {
            revokePermissions(pkg)
            ShizukuCommandRunner.execute("pm disable-user --user 0 $pkg")
            ShizukuCommandRunner.execute("am force-stop $pkg")
            QuarantineStore.add(context, QuarantineStore.QuarantinedApp(
                packageName = pkg,
                appName = label,
                reason = "手动救援隔离",
                quarantinedAt = System.currentTimeMillis()
            ))
            mio.lock.kill.core.protect.ProtectQuarantine.sync(context)
            AppLogger.i(TAG, "已隔离 $pkg")
        } catch (e: Exception) {
            AppLogger.e(TAG, "隔离异常: ${e.message}")
        }
    }
}
