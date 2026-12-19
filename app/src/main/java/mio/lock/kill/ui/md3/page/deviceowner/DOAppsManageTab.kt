package mio.lock.kill.ui.md3.page.deviceowner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 排序方式 */
enum class AppSortMode(val label: String) {
    LABEL("名称"),
    INSTALL_TIME("修改时间"),
    SIZE("安装包大小")
}

/** 可批量设置的四个属性 */
enum class BatchAttr(val label: String) {
    UNINSTALL_BLOCKED("阻止卸载"),
    USER_CONTROL_DISABLED("禁止用户控制"),
    METERED_DISABLED("禁用计量数据"),
    RETAIN_DATA("卸载后保留")
}

/**
 * 应用管理（第三个界面）。
 *
 * 列出所有第三方应用，支持按名称/修改时间/包大小排序与搜索；
 * 每个应用可点进详情单独设置，顶部可对已标记的应用批量设置四个属性。
 */
@Composable
fun DOAppsManageTab(isOwner: Boolean, onGoActivate: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var apps by remember { mutableStateOf<List<DpmActions.AppPolicy>>(emptyList()) }
    var keyword by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(AppSortMode.LABEL) }
    var detail by remember { mutableStateOf<DpmActions.AppPolicy?>(null) }

    // 批量选择模式
    var selectMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDialog by remember { mutableStateOf(false) }

    suspend fun load() {
        withContext(Dispatchers.IO) {
            val pm = context.packageManager

            val suspendedPkgs = DpmActions.getSuspendedPackages(context)
            val userCtrl = DpmActions.getUserControlDisabled(context)
            val metered = DpmActions.getMeteredDisabled(context)
            val retained = DpmActions.getRetained(context)

            val list = pm.getInstalledApplications(android.content.pm.PackageManager.GET_META_DATA)
                .filter { ai ->
                    ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0 &&
                        ai.packageName != context.packageName
                }
                .map { ai ->
                    val pkg = ai.packageName
                    DpmActions.AppPolicy(
                        packageName = pkg,
                        label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(pkg),
                        icon = runCatching { ai.loadIcon(pm).toBitmap(96, 96) }.getOrNull(),
                        installedAt = runCatching {
                            pm.getPackageInfo(pkg, 0).lastUpdateTime
                        }.getOrDefault(0L),
                        sizeBytes = runCatching {
                            java.io.File(ai.sourceDir).length()
                        }.getOrDefault(0L),
                        hidden = DpmActions.isAppHidden(context, pkg),
                        suspended = suspendedPkgs.contains(pkg),
                        uninstallBlocked = DpmActions.isUninstallBlocked(context, pkg),
                        userControlDisabled = userCtrl.contains(pkg),
                        meteredDisabled = metered.contains(pkg),
                        userDataRetained = retained.contains(pkg),
                        hasRestrictions = DpmActions.hasManagedConfig(context, pkg),
                        isSystem = false,
                    )
                }
            apps = list
        }
    }

    LaunchedEffect(isOwner) {
        if (!isOwner) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        load()
        loading = false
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

    // 排序 + 过滤
    val filtered = remember(apps, keyword, sort) {
        val kw = keyword.trim()
        val base = if (kw.isEmpty()) apps else apps.filter {
            it.label.contains(kw, true) || it.packageName.contains(kw, true)
        }
        when (sort) {
            AppSortMode.LABEL -> base.sortedBy { it.label.lowercase() }
            AppSortMode.INSTALL_TIME -> base.sortedByDescending { it.installedAt }
            AppSortMode.SIZE -> base.sortedByDescending { it.sizeBytes }
        }
    }

    Column(Modifier.fillMaxSize()) {
        // ---------- 搜索 ----------
        OutlinedTextField(
            value = keyword,
            onValueChange = { keyword = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("搜索应用") },
            leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
            singleLine = true,
            shape = MaterialTheme.shapes.large
        )

        // ---------- 排序 + 批量 ----------
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppSortMode.entries.forEach { mode ->
                FilterChip(
                    selected = sort == mode,
                    onClick = { sort = mode },
                    label = { Text(mode.label, fontSize = 12.sp) },
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                selectMode = !selectMode
                if (!selectMode) selected = emptySet()
            }) {
                Text(if (selectMode) "取消" else "批量")
            }
        }

        if (selectMode) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "已选 ${selected.size} 个",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    selected = if (selected.size == filtered.size) emptySet()
                    else filtered.map { it.packageName }.toSet()
                }) {
                    Text(if (selected.size == filtered.size) "全不选" else "全选")
                }
                Button(
                    onClick = { showBatchDialog = true },
                    enabled = selected.isNotEmpty(),
                    shape = MaterialTheme.shapes.large
                ) {
                    Text("批量设置")
                }
            }
        }

        HorizontalDivider(Modifier.padding(top = 4.dp))

        // ---------- 列表 ----------
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "没有匹配的应用",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filtered, key = { it.packageName }) { app ->
                AppManageRow(
                    app = app,
                    selectMode = selectMode,
                    selected = selected.contains(app.packageName),
                    onToggleSelect = {
                        selected = if (selected.contains(app.packageName))
                            selected - app.packageName else selected + app.packageName
                    },
                    onClick = {
                        if (selectMode) {
                            selected = if (selected.contains(app.packageName))
                                selected - app.packageName else selected + app.packageName
                        } else {
                            detail = app
                        }
                    }
                )
            }
        }
    }

    // ---------- 详情弹窗 ----------
    detail?.let { app ->
        AppDetailDialog(
            app = app,
            onDismiss = { detail = null },
            onChanged = {
                scope.launch { loading = true; load(); loading = false }
            }
        )
    }

    // ---------- 批量设置弹窗 ----------
    if (showBatchDialog) {
        BatchSetDialog(
            count = selected.size,
            onDismiss = { showBatchDialog = false },
            onConfirm = { attr, on ->
                scope.launch {
                    val pkgs = selected.toList()
                    withContext(Dispatchers.IO) {
                        when (attr) {
                            BatchAttr.UNINSTALL_BLOCKED ->
                                pkgs.forEach { DpmActions.setUninstallBlocked(context, it, on) }
                            BatchAttr.USER_CONTROL_DISABLED -> {
                                var cur = DpmActions.getUserControlDisabled(context)
                                pkgs.forEach {
                                    DpmActions.setUserControlDisabled(context, cur, it, on)
                                    cur = if (on) cur + it else cur - it
                                }
                            }
                            BatchAttr.METERED_DISABLED -> {
                                var cur = DpmActions.getMeteredDisabled(context)
                                pkgs.forEach {
                                    DpmActions.setMeteredDisabled(context, cur, it, on)
                                    cur = if (on) cur + it else cur - it
                                }
                            }
                            BatchAttr.RETAIN_DATA -> {
                                var cur = DpmActions.getRetained(context)
                                pkgs.forEach {
                                    DpmActions.setRetainData(context, cur, it, on)
                                    cur = if (on) cur + it else cur - it
                                }
                            }
                        }
                    }
                    showBatchDialog = false
                    selected = emptySet()
                    selectMode = false
                    loading = true
                    load()
                    loading = false
                }
            }
        )
    }
}

/** 单个应用行：图标 + 名称 + 属性标签（超长折叠） */
@Composable
private fun AppManageRow(
    app: DpmActions.AppPolicy,
    selectMode: Boolean,
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit
) {
    var expanded by remember(app.packageName) { mutableStateOf(false) }
    val tags = buildList {
        if (app.hidden) add("已隐藏")
        if (app.suspended) add("已挂起")
        if (app.uninstallBlocked) add("阻止卸载")
        if (app.userControlDisabled) add("禁止用户控制")
        if (app.meteredDisabled) add("禁用计量数据")
        if (app.userDataRetained) add("卸载后保留")
        if (app.hasRestrictions) add("托管配置")
    }

    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectMode) {
                androidx.compose.material3.Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggleSelect() }
                )
                Spacer(Modifier.width(4.dp))
            }

            Box(
                Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center
            ) {
                if (app.icon != null) {
                    androidx.compose.foundation.Image(
                        bitmap = app.icon.asImageBitmap(),
                        contentDescription = app.label,
                        modifier = Modifier.size(40.dp)
                    )
                } else {
                    Icon(
                        Icons.Default.Android, null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    app.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${formatSize(app.sizeBytes)} · ${formatDate(app.installedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (tags.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    if (expanded) {
                        // 展开：全部标签换行显示
                        val rows = tags.chunked(3)
                        rows.forEach { row ->
                            Row(
                                Modifier.padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                row.forEach { TagChip(it) }
                            }
                        }
                    } else {
                        // 折叠：只显示前两个 + 余量
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            tags.take(2).forEach { TagChip(it) }
                            if (tags.size > 2) {
                                Text(
                                    "+${tags.size - 2}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (tags.isNotEmpty()) {
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        if (expanded) "收起" else "展开",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TagChip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.extraSmall
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> "-"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024)
    else -> "%.2f GB".format(bytes / 1024.0 / 1024 / 1024)
}

private fun formatDate(ts: Long): String =
    if (ts <= 0) "-" else SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(ts))

/** 批量设置弹窗：选择属性和开关 */
@Composable
private fun BatchSetDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: (BatchAttr, Boolean) -> Unit
) {
    var attr by remember { mutableStateOf(BatchAttr.UNINSTALL_BLOCKED) }
    var enable by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("批量设置 $count 个应用") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "属性",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                BatchAttr.entries.forEach { a ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { attr = a }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = attr == a,
                            onClick = { attr = a }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(a.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider()
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (enable) "启用该属性" else "关闭该属性",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = enable, onCheckedChange = { enable = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(attr, enable) },
                shape = MaterialTheme.shapes.large
            ) { Text("应用") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
