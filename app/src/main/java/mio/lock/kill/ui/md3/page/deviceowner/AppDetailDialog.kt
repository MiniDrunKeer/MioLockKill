package mio.lock.kill.ui.md3.page.deviceowner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 应用详情：对单个应用执行设备所有者级操作。
 *
 * 开关类项目实时生效并回读；
 * 危险操作（清除存储、卸载）需要二次确认。
 */
@Composable
fun AppDetailDialog(
    app: DpmActions.AppPolicy,
    onDismiss: () -> Unit,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var cur by remember(app.packageName) { mutableStateOf(app) }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmWipe by remember { mutableStateOf(false) }
    var confirmUninstall by remember { mutableStateOf(false) }
    var showConfig by remember { mutableStateOf(false) }

    suspend fun refresh() {
        withContext(Dispatchers.IO) {
            cur = cur.copy(
                hidden = DpmActions.isAppHidden(context, app.packageName),
                suspended = DpmActions.getSuspendedPackages(context).contains(app.packageName),
                uninstallBlocked = DpmActions.isUninstallBlocked(context, app.packageName),
                userControlDisabled = DpmActions.getUserControlDisabled(context)
                    .contains(app.packageName),
                meteredDisabled = DpmActions.getMeteredDisabled(context)
                    .contains(app.packageName),
                userDataRetained = DpmActions.getRetained(context).contains(app.packageName),
                hasRestrictions = DpmActions.hasManagedConfig(context, app.packageName),
            )
        }
    }

    fun run(key: String, block: suspend () -> DpmActions.R) {
        busy = key
        scope.launch {
            val r = block()
            if (!r.ok) error = r.msg
            refresh()
            onChanged()
            busy = null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                val iconBitmap = cur.icon
                if (iconBitmap != null) {
                    androidx.compose.foundation.Image(
                        bitmap = iconBitmap.asImageBitmap(),
                        contentDescription = cur.label,
                        modifier = Modifier.size(44.dp)
                    )
                } else {
                    Icon(Icons.Default.Android, null)
                }
            }
        },
        title = { Text(cur.label, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    cur.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            it,
                            Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // ---- 开关类 ----
                ActionSwitch(
                    "挂起", "冻结应用进程，点开即退出",
                    cur.suspended, busy == "suspend"
                ) { on ->
                    run("suspend") {
                        DpmActions.setPackagesSuspended(context, listOf(app.packageName), on)
                    }
                }
                ActionSwitch(
                    "隐藏", "从桌面与应用列表中移除",
                    cur.hidden, busy == "hide"
                ) { on ->
                    run("hide") { DpmActions.setApplicationHidden(context, app.packageName, on) }
                }
                ActionSwitch(
                    "阻止卸载", "用户无法卸载该应用",
                    cur.uninstallBlocked, busy == "unblock"
                ) { on ->
                    run("unblock") { DpmActions.setUninstallBlocked(context, app.packageName, on) }
                }
                ActionSwitch(
                    "禁止用户控制", "用户无法强行停止或清除数据",
                    cur.userControlDisabled, busy == "userctrl"
                ) { on ->
                    run("userctrl") {
                        val c = DpmActions.getUserControlDisabled(context)
                        DpmActions.setUserControlDisabled(context, c, app.packageName, on)
                    }
                }
                ActionSwitch(
                    "禁用计量数据", "该应用无法在计费网络下使用数据",
                    cur.meteredDisabled, busy == "metered"
                ) { on ->
                    run("metered") {
                        val c = DpmActions.getMeteredDisabled(context)
                        DpmActions.setMeteredDisabled(context, c, app.packageName, on)
                    }
                }
                ActionSwitch(
                    "卸载后保留", "卸载该应用时保留其数据",
                    cur.userDataRetained, busy == "retain"
                ) { on ->
                    run("retain") {
                        val c = DpmActions.getRetained(context)
                        DpmActions.setRetainData(context, c, app.packageName, on)
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 6.dp))

                // ---- 动作类 ----
                ActionRow(
                    "托管配置",
                    if (cur.hasRestrictions) "已设置" else "未设置",
                    busy == "config"
                ) { showConfig = true }

                ActionRow("清除存储", "删除该应用全部数据", busy == "wipe") {
                    confirmWipe = true
                }

                ActionRow(
                    "卸载",
                    "从设备上移除该应用",
                    busy == "uninstall",
                    danger = true
                ) { confirmUninstall = true }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )

    // ---- 清除存储确认 ----
    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            icon = { Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("清除存储？") },
            text = { Text("将永久删除 ${cur.label} 的全部数据，无法恢复。") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmWipe = false
                        run("wipe") { DpmActions.clearAppData(context, app.packageName) }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("确认清除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipe = false }) { Text("取消") }
            }
        )
    }

    // ---- 卸载确认 ----
    if (confirmUninstall) {
        AlertDialog(
            onDismissRequest = { confirmUninstall = false },
            icon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("卸载应用？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("将向系统请求卸载 ${cur.label}。")
                    if (cur.uninstallBlocked) {
                        Text(
                            "该应用已开启「阻止卸载」，需要先关闭再试。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmUninstall = false
                        busy = "uninstall"
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    val intent = android.content.Intent(
                                        android.content.Intent.ACTION_DELETE,
                                        android.net.Uri.parse("package:${app.packageName}")
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(intent)
                                    true
                                }.getOrElse {
                                    error = it.message
                                    false
                                }
                            }
                            busy = null
                            if (ok) onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("去卸载") }
            },
            dismissButton = {
                TextButton(onClick = { confirmUninstall = false }) { Text("取消") }
            }
        )
    }

    // ---- 托管配置 ----
    if (showConfig) {
        ManagedConfigDialog(app.packageName, onDismiss = { showConfig = false }) {
            showConfig = false
            scope.launch { refresh(); onChanged() }
        }
    }
}

@Composable
private fun ActionSwitch(
    title: String,
    desc: String,
    checked: Boolean,
    busy: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                desc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun ActionRow(
    title: String,
    desc: String,
    busy: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (danger) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface
            )
            Text(
                desc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            TextButton(onClick = onClick) {
                Text(if (title == "托管配置") "查看" else "执行")
            }
        }
    }
}

/**
 * 托管配置编辑器。
 *
 * 以 key=value 的纯文本形式编辑 Bundle。
 * 每行一个键值对，空行与 # 开头的行忽略。
 */
@Composable
fun ManagedConfigDialog(
    packageName: String,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(packageName) {
        val b = DpmActions.getManagedConfig(context, packageName)
        text = b.keySet().sorted().joinToString("\n") { k ->
            "$k=${b.get(k) ?: ""}"
        }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("托管配置") },
        text = {
            Column(Modifier.heightIn(max = 420.dp)) {
                Text(
                    packageName,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                if (loading) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                    }
                } else {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp),
                        placeholder = { Text("key=value\n每行一个键值对") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        )
                    )
                }
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    scope.launch {
                        val bundle = android.os.Bundle()
                        text.lines().forEach { line ->
                            val t = line.trim()
                            if (t.isEmpty() || t.startsWith("#")) return@forEach
                            val idx = t.indexOf('=')
                            if (idx > 0) {
                                bundle.putString(t.substring(0, idx), t.substring(idx + 1))
                            }
                        }
                        val r = withContext(Dispatchers.IO) {
                            DpmActions.setManagedConfig(context, packageName, bundle)
                        }
                        if (!r.ok) error = r.msg else onSaved()
                    }
                },
                shape = MaterialTheme.shapes.large
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
