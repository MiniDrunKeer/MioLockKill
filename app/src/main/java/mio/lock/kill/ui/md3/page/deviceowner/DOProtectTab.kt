package mio.lock.kill.ui.md3.page.deviceowner

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 防护面板（激活后的第一个界面）。
 *
 * 分三组：
 *  1. 设备保护 —— 禁止恢复出厂、安全模式、添加用户等
 *  2. 隐私与硬件 —— 摄像头、截屏、音量、蓝牙
 *  3. 用户操作 —— 安装/卸载应用、调试、系统更新
 */
@Composable
fun DOProtectTab(isOwner: Boolean, onGoActivate: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var enabledSet by remember { mutableStateOf<Set<String>>(emptySet()) }
    var cameraOff by remember { mutableStateOf(false) }
    var screenOff by remember { mutableStateOf(false) }
    var statusBarOff by remember { mutableStateOf(false) }
    var busyKey by remember { mutableStateOf<String?>(null) }
    var lastError by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        withContext(Dispatchers.IO) {
            enabledSet = DpmActions.queryGlobalRestrictions(context)
            cameraOff = DpmActions.isCameraDisabled(context)
            screenOff = DpmActions.isScreenCaptureDisabled(context)
            statusBarOff = DpmActions.isStatusBarDisabled(context)
        }
    }

    // 每次进入本页都重新读取一次策略状态，避免 isOwner 首帧为 false 时跳过加载
    var firstLoad by remember { mutableStateOf(true) }
    LaunchedEffect(isOwner, firstLoad) {
        if (!isOwner) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        reload()
        loading = false
        firstLoad = false
    }

    fun toggleRestriction(r: DpmActions.GlobalRestriction, on: Boolean) {
        busyKey = r.key
        scope.launch {
            val res = DpmActions.setGlobalRestriction(context, r.key, on)
            if (!res.ok) lastError = "${r.label}: ${res.msg}"
            reload()
            busyKey = null
        }
    }

    fun toggleHardware(key: String, on: Boolean) {
        busyKey = key
        scope.launch {
            val res = when (key) {
                "camera" -> DpmActions.setCameraDisabled(context, on)
                "screen" -> DpmActions.setScreenCaptureDisabled(context, on)
                "status" -> DpmActions.setStatusBarDisabled(context, on)
                else -> DpmActions.R(false, "unknown")
            }
            if (!res.ok) lastError = res.msg
            reload()
            busyKey = null
        }
    }

    if (!isOwner) {
        NotActivatedView(onGoActivate)
        return
    }

    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ---------- 顶部状态 ----------
        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.VerifiedUser, null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "设备所有者已激活",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        val activeCount = enabledSet.size +
                            listOf(cameraOff, screenOff, statusBarOff).count { it }
                        Text(
                            "已启用 $activeCount 项防护策略",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        lastError?.let { err ->
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Default.Warning, null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // ---------- 硬件开关 ----------
        item { SectionHeader("硬件与隐私") }
        item {
            PolicyCard {
                HardwareRow(
                    title = "禁止使用摄像头",
                    desc = "完全禁用相机，所有应用无法调用",
                    icon = Icons.Default.CameraAlt,
                    checked = cameraOff,
                    enabled = busyKey != "camera",
                    onCheckedChange = { toggleHardware("camera", it) }
                )
                HorizontalDivider()
                HardwareRow(
                    title = "禁止屏幕捕获",
                    desc = "阻止截屏、录屏与投射",
                    icon = Icons.Default.Lock,
                    checked = screenOff,
                    enabled = busyKey != "screen",
                    onCheckedChange = { toggleHardware("screen", it) }
                )
                HorizontalDivider()
                HardwareRow(
                    title = "锁定状态栏",
                    desc = "禁用下拉通知栏，防止绕过",
                    icon = Icons.Default.Lock,
                    checked = statusBarOff,
                    enabled = busyKey != "status",
                    onCheckedChange = { toggleHardware("status", it) }
                )
            }
        }

        // ---------- 分组：设备保护 ----------
        item { SectionHeader("设备保护") }
        items(
            listOf(
                DpmActions.GlobalRestriction.FACTORY_RESET,
                DpmActions.GlobalRestriction.SAFE_BOOT,
                DpmActions.GlobalRestriction.ADD_USER,
                DpmActions.GlobalRestriction.DEBUGGING_FEATURES,
            )
        ) { r ->
            PolicyCard(single = true) {
                RestrictionRow(
                    r, enabledSet.contains(r.key), busyKey != r.key
                ) { toggleRestriction(r, it) }
            }
        }

        // ---------- 分组：网络与通信 ----------
        item { SectionHeader("网络与通信") }
        item {
            PolicyCard {
                listOf(
                    DpmActions.GlobalRestriction.CONFIG_WIFI,
                    DpmActions.GlobalRestriction.BLUETOOTH,
                    DpmActions.GlobalRestriction.SHARE_LOCATION,
                    DpmActions.GlobalRestriction.SMS,
                    DpmActions.GlobalRestriction.OUTGOING_CALLS,
                    DpmActions.GlobalRestriction.NETWORK_RESET,
                ).forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider()
                    RestrictionRow(r, enabledSet.contains(r.key), busyKey != r.key) {
                        toggleRestriction(r, it)
                    }
                }
            }
        }

        // ---------- 分组：用户操作 ----------
        item { SectionHeader("用户操作限制") }
        item {
            PolicyCard {
                listOf(
                    DpmActions.GlobalRestriction.ADJUST_VOLUME,
                    DpmActions.GlobalRestriction.INSTALL_APPS,
                    DpmActions.GlobalRestriction.UNINSTALL_APPS,
                    DpmActions.GlobalRestriction.CREATE_WINDOWS,
                    DpmActions.GlobalRestriction.SYSTEM_UPDATE,
                    DpmActions.GlobalRestriction.MOUNT_PHYSICAL_MEDIA,
                    DpmActions.GlobalRestriction.AMBIENT_DISPLAY,
                ).forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider()
                    RestrictionRow(r, enabledSet.contains(r.key), busyKey != r.key) {
                        toggleRestriction(r, it)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun PolicyCard(single: Boolean = false, content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (single) Box(Modifier.padding(horizontal = 4.dp)) { content() }
        else Column { content() }
    }
}

@Composable
private fun RestrictionRow(
    r: DpmActions.GlobalRestriction,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(r.label, style = MaterialTheme.typography.bodyLarge)
            Text(
                r.desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun HardwareRow(
    title: String,
    desc: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon, null,
            tint = if (checked) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** 未激活时的空状态 */
@Composable
fun NotActivatedView(onGoActivate: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.Warning, null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "尚未激活设备所有者",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "以下所有策略都依赖设备所有者权限，激活后才能使用",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.Button(
            onClick = onGoActivate,
            shape = MaterialTheme.shapes.large
        ) {
            Text("去激活")
        }
    }
}
