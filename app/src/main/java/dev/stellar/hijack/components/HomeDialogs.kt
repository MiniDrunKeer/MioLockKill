package dev.stellar.hijack.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.window.DialogProperties
import dev.stellar.hijack.ActivationState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LogDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    logs: List<String>,
    onClear: () -> Unit,
    onToast: (String) -> Unit
) {
    if (!show) return
    val context = LocalContext.current

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.8f), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(20.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("运行日志", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Row {
                        TextButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("logs", logs.joinToString("\n")))
                            onToast("已复制")
                        }) { Text("复制") }
                        TextButton(onClick = onClear) { Text("清空") }
                        TextButton(onClick = onDismiss) { Text("关闭") }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                        if (logs.isEmpty()) Text("暂无日志", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else logs.forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}

@Composable
fun RootActivateDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    if (!show) return
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Root 激活", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(12.dp))
                Text("即将请求 Root 权限并拉起 Stellar 服务", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                    Button(onClick = { onDismiss(); onConfirm() }) { Text("确认激活") }
                }
            }
        }
    }
}

@Composable
fun StopConfirmDialog(
    show: Boolean,
    isStopping: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    if (!show) return
    Dialog(onDismissRequest = { if (!isStopping) onDismiss() }) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("停止 Stellar 服务", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(12.dp))
                Text("将终止 stellar_server 进程，所有已授权应用会立即失去特权。", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = onDismiss, enabled = !isStopping) { Text("取消") }
                    Button(onClick = onConfirm, enabled = !isStopping) { Text("确认停止") }
                }
            }
        }
    }
}

@Composable
fun ActivationDialog(
    act: ActivationState?,
    onDismiss: () -> Unit
) {
    if (act == null) return
    Dialog(
        onDismissRequest = { if (!act.running) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = !act.running, dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.7f)) {
            Column(Modifier.padding(20.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(act.title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    when {
                        act.running -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        act.success == true -> Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                        else -> Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val scroll = rememberScrollState()
                    LaunchedEffect(act.logs.size) { scroll.animateScrollTo(scroll.maxValue) }
                    Column(Modifier.padding(12.dp).verticalScroll(scroll)) {
                        if (act.logs.isEmpty()) Text("等待输出…", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else act.logs.forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (!act.running) TextButton(onClick = onDismiss) { Text("关闭") }
                }
            }
        }
    }
}
