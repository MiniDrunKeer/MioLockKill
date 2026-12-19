package dev.stellar.hijack

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.ui.ThemeManager
import mio.lock.kill.core.accessibility.AccessibilityHelper
import mio.lock.kill.ui.ThemeMode
import mio.lock.kill.ui.common.theme.rememberAppColorScheme
import roro.stellar.manager.adb.AdbMdns

class PairingGuideActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val themeSettings by ThemeManager.settings.collectAsState()
            val isDark = when (themeSettings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val colorScheme = rememberAppColorScheme(themeSettings, isDark)

            MaterialTheme(colorScheme = colorScheme) {
                PairingGuideScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isSearching by remember { mutableStateOf(false) }
    // 无障碍自动配对状态
    var autoPairing by remember { mutableStateOf(false) }
    var autoLog by remember { mutableStateOf("") }

    // 自动搜寻并替换通知
    fun searchAndNotify() {
        if (isSearching) return
        scope.launch {
            isSearching = true
            // 1. 发出“正在搜索”通知
            PairingNotifier.postSearching(context)
            
            // 2. 在后台搜寻（最长 25 秒）
            val port = withContext(Dispatchers.IO) {
                val takeover = Takeover(context.applicationContext)
                takeover.discover(AdbMdns.TLS_PAIRING) { }
            }
            
            // 3. 搜到后更新同一条通知，没搜到就取消
            withContext(Dispatchers.Main) {
                if (port != null) {
                    PairingNotifier.postPrompt(context, port)
                } else {
                    PairingNotifier.cancel(context)
                }
            }
            isSearching = false
        }
    }

    // 进入页面立刻开始搜寻，并发出提示通知
    LaunchedEffect(Unit) {
        searchAndNotify()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("配对", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            InfoCard(
                icon = Icons.Default.Notifications,
                title = "通知配对",
                content = "一条来自本应用的通知将帮助您完成配对。请在通知栏直接输入 6 位配对码。"
            )

            InfoCard(
                icon = Icons.Default.Info,
                title = "本地网络访问",
                content = "无线调试需要访问本地网络。部分系统（如 MIUI）可能会在后台限制网络。若无法发现服务，请尝试关闭电池优化。"
            )

            // ★ 无障碍自动配对：走无障碍自动点进无线调试页并读取配对码
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, null, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("无障碍自动配对", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "手不用动：自动打开无线调试、点开配对入口、读配对码并完成握手。需要先开启本应用的无障碍服务。",
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    if (autoLog.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            autoLog,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (autoPairing) {
                                AutoPairing.cancel()
                                autoPairing = false
                                autoLog = "已取消"
                            } else if (!AutoPairing.isAccessibilityEnabled(context)) {
                                // 没开无障碍：先去申请，不要在这里直接失败
                                autoLog = "请先在系统设置里开启「${context.getString(mio.lock.kill.R.string.app_name)}」的无障碍服务"
                                AccessibilityHelper(context).openAccessibilitySettings()
                            } else {
                                autoPairing = true
                                autoLog = "准备中…"
                                AutoPairing.start(
                                    context = context,
                                    onLog = { msg -> autoLog = msg },
                                    onDone = { ok ->
                                        autoPairing = false
                                        autoLog = if (ok) "✓ 自动配对成功" else "✗ 自动配对失败，请手动完成"
                                    }
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        enabled = true
                    ) {
                        Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (autoPairing) "停止自动配对" else "无障碍自动配对")
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            StepCard(
                step = 1,
                title = "打开无线调试",
                desc = "进入“开发者选项” -> “无线调试”。注意：必须点击“无线调试”文字左侧进入新页面，仅打开右侧开关是无效的。",
                actionText = "前往开发者选项",
                onAction = {
                    // 去系统设置前，再发一次搜索（覆盖旧通知）
                    searchAndNotify()
                    try {
                        val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                            putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
                        }
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        try {
                            context.startActivity(Intent("android.settings.WIRELESS_DEBUGGING_SETTINGS"))
                        } catch (e2: Exception) {
                            context.startActivity(Intent(Settings.ACTION_SETTINGS))
                        }
                    }
                }
            )

            StepCard(
                step = 2,
                title = "在通知中输入配对码",
                desc = "应用正在后台自动搜寻配对服务，找到后通知栏会自动变为输入框。若几分钟仍未出现，请回到本页重新前往开发者选项。",
                actionText = null // ★ 移除没用的按钮
            )

            StepCard(
                step = 3,
                title = "返回并启动",
                desc = "配对成功后，返回到首页，点击“启动”按钮即可拉起服务。",
                actionText = null
            )

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun InfoCard(icon: ImageVector, title: String, content: String) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, null, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(16.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(4.dp))
                Text(content, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}

@Composable
fun StepCard(
    step: Int,
    title: String,
    desc: String,
    actionText: String?,
    enabled: Boolean = true,
    onAction: (() -> Unit)? = null
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(step.toString(), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(4.dp))
            Text(desc, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 20.sp)
            
            if (actionText != null && onAction != null) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onAction,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(actionText)
                }
            }
        }
    }
}