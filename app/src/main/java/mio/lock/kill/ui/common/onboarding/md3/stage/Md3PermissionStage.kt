package mio.lock.kill.ui.common.onboarding.md3.stage

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import mio.lock.kill.core.auth.AuthModeManager
import mio.lock.kill.core.shell.StellarAuth
import mio.lock.kill.ui.common.toast.MioToasterHolder
import kotlin.concurrent.thread

@Composable
fun Md3PermissionStage(onCanNext: (Boolean) -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableStateOf(0) }

    val allFilesOk = remember(tick) { hasAllFiles(context) }
    val notifOk = remember(tick) { hasNotif(context) }
    val overlayOk = remember(tick) { hasOverlay(context) }
    val queriesOk = remember(tick) { hasQueriesAllPackages(context) }
    val rootOk = remember(tick) { AuthModeManager.isRootAvailable() }
    val shizukuOk = remember(tick) { StellarAuth.isMyService() }
    val shizukuBinderAlive = remember(tick) { StellarAuth.isBinderAlive() }
    val serverPkg = remember(tick) { if (shizukuBinderAlive) StellarAuth.getServiceManagerPackage() else null }

    LaunchedEffect(Unit) { onCanNext(true) }

    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(800)
            tick++
        }
    }

    val missingRequired = !(allFilesOk && notifOk && overlayOk && queriesOk)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(16.dp))

            AnimatedVisibility(visible = missingRequired) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "必要权限未开启，部分功能可能无法正常运行。你可以手动授权，或强制继续。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Text(
                "权限申请",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "前 4 项建议开启以获得完整体验；Root / Shizuku 可选。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))

            PermissionCard(
                icon = Icons.Outlined.Folder,
                title = "所有文件访问权限",
                description = "读写文件、扫描已安装应用、导出日志",
                granted = allFilesOk,
                required = true,
                onClick = { openAllFiles(context) }
            )
            PermissionCard(
                icon = Icons.Outlined.Notifications,
                title = "通知权限",
                description = "显示保活服务的运行状态和拦截通知",
                granted = notifOk,
                required = true,
                onClick = { openNotif(context) }
            )
            PermissionCard(
                icon = Icons.Outlined.Window,
                title = "悬浮窗权限",
                description = "拦截时显示提示层与拦截动画",
                granted = overlayOk,
                required = true,
                onClick = { openOverlay(context) }
            )
            PermissionCard(
                icon = Icons.Outlined.Apps,
                title = "获取应用列表",
                description = "用于扫描已安装应用和显示应用信息",
                granted = queriesOk,
                required = true,
                onClick = { openQueriesSetting(context) }
            )
            PermissionCard(
                icon = Icons.Outlined.Security,
                title = "Root 权限",
                description = "强力的冻结 / 卸载 / 保活能力（可选）",
                granted = rootOk,
                required = false,
                onClick = { try { Runtime.getRuntime().exec("su -c exit") } catch (_: Exception) {} }
            )

            PermissionCard(
                icon = Icons.Outlined.Android,
                title = "Shizuku 权限",
                description = when {
                    shizukuOk -> "已连接本 App 的 Stellar 服务"
                    shizukuBinderAlive -> "检测到旧服务（$serverPkg），点击强行终止"
                    else -> "无需 Root 的高权限方案（可选）"
                },
                granted = shizukuOk,
                required = false,
                onClick = {
                    when {
                        shizukuOk -> requestShizukuPermission()
                        shizukuBinderAlive -> {
                            MioToasterHolder.show("正在强制终止旧服务...")
                            thread {
                                val ok = dev.stellar.hijack.Takeover(context.applicationContext).stopServer { }
                                Handler(Looper.getMainLooper()).post {
                                    if (ok) MioToasterHolder.success("旧服务已清理，请回首页重新启动")
                                    else MioToasterHolder.error("清理失败，请前往首页重新激活")
                                    context.startActivity(Intent(context, dev.stellar.hijack.MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                                }
                            }
                        }
                        else -> {
                            MioToasterHolder.show("请先启动 Stellar 服务")
                            context.startActivity(Intent(context, dev.stellar.hijack.MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                        }
                    }
                }
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun requestShizukuPermission() {
    runCatching { roro.stellar.Stellar.requestPermission(requestCode = 0) }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    required: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (granted) colorScheme.primaryContainer.copy(alpha = 0.35f)
            else colorScheme.surfaceContainerLow
        ),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (granted) colorScheme.primary else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(description, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                shape = CircleShape,
                color = when {
                    granted -> colorScheme.primary
                    required -> colorScheme.errorContainer
                    else -> colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = when {
                        granted -> "已授予"
                        required -> "去授予"
                        else -> "可选"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        granted -> colorScheme.onPrimary
                        required -> colorScheme.onErrorContainer
                        else -> colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun hasAllFiles(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
    else ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

private fun hasNotif(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    else true

private fun hasOverlay(context: Context): Boolean = Settings.canDrawOverlays(context)

private fun hasQueriesAllPackages(context: Context): Boolean {
    return try {
        context.packageManager.getInstalledApplications(0).size > 10
    } catch (e: Exception) { false }
}

private fun openAllFiles(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        try {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                .setData(Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    } else {
        val activity = context as? Activity
        if (activity != null) ActivityCompat.requestPermissions(activity,
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE), 1001)
    }
}

private fun openNotif(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {}
}

private fun openOverlay(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
            .setData(Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {}
}

private fun openQueriesSetting(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {}
}
