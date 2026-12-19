package dev.stellar.hijack

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import dev.stellar.hijack.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ActivationState(
    val title: String,
    val logs: List<String> = emptyList(),
    val running: Boolean = true,
    val success: Boolean? = null,
)

@Composable
fun HomeScreen(viewModel: HomeViewModel, onToast: (String) -> Unit) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val takeover = remember { Takeover(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var showLogDialog by remember { mutableStateOf(false) }
    var showRootDialog by remember { mutableStateOf(false) }
    var showStopDialog by remember { mutableStateOf(false) }
    var showAdbDialog by remember { mutableStateOf(false) }
    var adbCommand by remember { mutableStateOf("") }

    var activation by remember { mutableStateOf<ActivationState?>(null) }
    var isStopping by remember { mutableStateOf(false) }

    fun pushActivationLog(line: String) {
        mainHandler.post {
            val cur = activation ?: return@post
            activation = cur.copy(logs = cur.logs + line)
        }
    }

    fun finishActivation(ok: Boolean) {
        mainHandler.post {
            val cur = activation ?: return@post
            activation = cur.copy(running = false, success = ok)

            viewModel.refreshStatus(context.applicationContext)

            if (ok) {
                scope.launch {
                    delay(800)
                    activation = null
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshStatus(context.applicationContext)
    }

    LaunchedEffect(activation) {
        if (activation == null) {
            viewModel.refreshStatus(context.applicationContext)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(4.dp))

        TopStatusCards(
            isRunning = state.isRunning,
            scopeText = state.scopeText,
            authorizedCount = state.apps.count { it.state == 1 },
            isStopping = isStopping,
            onLongPress = { showLogDialog = true },
            onStopClick = { showStopDialog = true }
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "启动方式",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp)
        )

        LaunchMethodCard(
            icon = Icons.Outlined.Build,
            title = "启动 (针对已 root 设备)",
            description = "通过 Root 权限直接拉起 Stellar 服务",
            onClick = { showRootDialog = true }
        )

        WirelessDebugCard(
            takeover = takeover,
            viewModel = viewModel,
            onToast = onToast,
            startActivation = { activation = ActivationState(title = "无线调试启动") },
            pushActivationLog = ::pushActivationLog,
            finishActivation = ::finishActivation
        )

        LaunchMethodCard(
            icon = Icons.Outlined.DeveloperMode,
            title = "通过 ADB 启动",
            description = "在电脑终端或 Termux 中执行命令",
            onClick = {
                scope.launch {
                    val path = withContext(Dispatchers.IO) {
                        takeover.exportAdbScript { viewModel.log(it) }
                    }
                    if (path != null) {
                        adbCommand = "adb shell sh $path ${context.packageName} \"${context.applicationInfo.sourceDir}\""
                        showAdbDialog = true
                    } else {
                        onToast("导出脚本失败")
                    }
                }
            }
        )

        Spacer(Modifier.height(32.dp))
    }

    LogDialog(
        show = showLogDialog,
        onDismiss = { showLogDialog = false },
        logs = state.logs,
        onClear = { viewModel.clearLogs() },
        onToast = onToast
    )

    RootActivateDialog(
        show = showRootDialog,
        onDismiss = { showRootDialog = false },
        onConfirm = {
            activation = ActivationState(title = "Root 激活")
            takeover.activateRoot(
                onLog = { line -> viewModel.log(line); pushActivationLog(line) },
                onDone = { ok -> viewModel.log("Root 接管: $ok"); finishActivation(ok) }
            )
        }
    )

    StopConfirmDialog(
        show = showStopDialog,
        isStopping = isStopping,
        onDismiss = { showStopDialog = false },
        onConfirm = {
            showStopDialog = false
            isStopping = true
            activation = ActivationState(title = "停止服务")
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    takeover.stopServer { line ->
                        viewModel.log(line)
                        pushActivationLog(line)
                    }
                }
                isStopping = false
                onToast(if (ok) "服务已停止" else "停止失败，可能无 root/shell 权限")
                finishActivation(ok)
            }
        }
    )

    ActivationDialog(act = activation, onDismiss = { activation = null })

    if (showAdbDialog) {
        AdbCommandDialog(
            command = adbCommand,
            onDismiss = { showAdbDialog = false },
            onToast = onToast
        )
    }
}

@Composable
fun AdbCommandDialog(
    command: String,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(Modifier.padding(24.dp)) {
                Text("ADB 启动命令", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text(
                    "请在电脑终端或手机的 Termux/Shizuku 终端中执行以下命令：",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = command,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Spacer(Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 分享按钮
                    TextButton(onClick = {
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, command)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "分享命令"))
                    }) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("分享")
                    }

                    Spacer(Modifier.width(8.dp))

                    // 复制按钮
                    Button(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("cmd", command))
                        onToast("命令已复制到剪贴板")
                    }) {
                        Text("复制")
                    }

                    Spacer(Modifier.width(8.dp))

                    // 关闭按钮
                    TextButton(onClick = onDismiss) {
                        Text("关闭")
                    }
                }
            }
        }
    }
}