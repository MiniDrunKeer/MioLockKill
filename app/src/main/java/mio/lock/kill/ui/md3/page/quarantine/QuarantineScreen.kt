package mio.lock.kill.ui.md3.page.quarantine

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import mio.lock.kill.core.quarantine.QuarantineStore
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.toast.MioToasterHolder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuarantineScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(QuarantineStore.load(context)) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { running = mio.lock.kill.core.protect.ProtectQuarantine.isRunning(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("隔离区") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "返回") }
                }
            )
        }
    ) { padding ->
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("隔离区为空", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(padding)) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = if (running) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (running) "持续压制运行中" else "持续压制已停止",
                            modifier = Modifier.weight(1f),
                            color = if (running) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onErrorContainer
                        )
                        if (!running) {
                            TextButton(onClick = {
                                Thread {
                                    mio.lock.kill.core.protect.ProtectQuarantine.sync(context)
                                    running = mio.lock.kill.core.protect.ProtectQuarantine.isRunning(context)
                                }.start()
                            }) { Text("启动") }
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(list, key = { it.packageName }) { app ->
                        QuarantineItem(
                            app = app,
                            onRelease = {
                                Thread {
                                    val r = mio.lock.kill.core.protect.SuspectActions.release(
                                        context, app.packageName
                                    )
                                    if (r.ok) MioToasterHolder.success("已移出隔离区")
                                    else MioToasterHolder.error(r.message.ifBlank { "移出失败" })
                                    list = QuarantineStore.load(context)
                                    running = mio.lock.kill.core.protect.ProtectQuarantine.isRunning(context)
                                }.start()
                            },
                            onForceDelete = {
                                Thread {
                                    val r = mio.lock.kill.core.protect.SuspectActions.uninstall(
                                        context, app.packageName
                                    )
                                    if (r.ok) MioToasterHolder.success("已删除")
                                    else MioToasterHolder.error(r.message.ifBlank { "删除失败" })
                                    list = QuarantineStore.load(context)
                                    running = mio.lock.kill.core.protect.ProtectQuarantine.isRunning(context)
                                }.start()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuarantineItem(
    app: QuarantineStore.QuarantinedApp,
    onRelease: () -> Unit,
    onForceDelete: () -> Unit
) {
    val context = LocalContext.current
    val icon = remember(app.packageName) {
        try {
            val d: Drawable = context.packageManager.getApplicationIcon(app.packageName)
            d.toBitmap(96, 96).asImageBitmap()
        } catch (e: Exception) { null }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (icon != null) Image(bitmap = icon, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.appName.ifBlank { app.packageName }, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(app.packageName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("隔离于 ${formatTime(app.quarantinedAt)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRelease, modifier = Modifier.weight(1f)) { Text("移出隔离") }
                Button(
                    onClick = onForceDelete,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                ) { Text("强行删除") }
            }
        }
    }
}

private fun formatTime(ts: Long) = if (ts <= 0) "" else SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ts))
