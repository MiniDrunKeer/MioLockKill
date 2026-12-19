package dev.stellar.hijack.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.stellar.hijack.HomeViewModel
import dev.stellar.hijack.PairingGuideActivity
import dev.stellar.hijack.Takeover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import roro.stellar.manager.adb.AdbMdns

@Composable
fun WirelessDebugCard(
    takeover: Takeover,
    viewModel: HomeViewModel,
    onToast: (String) -> Unit,
    startActivation: () -> Unit,
    pushActivationLog: (String) -> Unit,
    finishActivation: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasNotificationPerm by remember { mutableStateOf(false) }

    fun checkPerm() {
        hasNotificationPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    LaunchedEffect(Unit) { checkPerm() }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Wifi, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("通过无线调试启动", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(12.dp))

            if (!hasNotificationPerm) {
                // 没权限：红框警告
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("配对过程需要您与通知交互。请允许发布通知。", color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    })
                                } else {
                                    onToast("请前往系统设置开启通知")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                        ) {
                            Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("通知设置")
                        }
                    }
                }
            } else {
                Text("在 Android 11 或更高版本上，您可以配对后直接启动，无需连接计算机。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // ★ 配对按钮：跳转到教程页面
                    Button(
                        onClick = {
                            context.startActivity(Intent(context, PairingGuideActivity::class.java))
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("去配对")
                    }

                    // 启动按钮：直接发现端口并拉起
                    FilledTonalButton(
                        onClick = {
                            startActivation()
                            scope.launch {
                                viewModel.log("开始无线接管...")
                                withContext(Dispatchers.IO) {
                                    val port = takeover.discover(AdbMdns.TLS_CONNECT) { viewModel.log(it) }
                                    if (port == null) {
                                        pushActivationLog("未找到调试端口，请返回无线调试首页")
                                        finishActivation(false)
                                        return@withContext
                                    }
                                    takeover.hijack(
                                        manualPort = port,
                                        onLog = { line -> viewModel.log(line); pushActivationLog(line) },
                                        onDone = { ok -> viewModel.log("无线接管: $ok"); finishActivation(ok) }
                                    )
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("启动") }
                }
            }
        }
    }
}