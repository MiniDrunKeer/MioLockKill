package mio.lock.kill.ui.miuix.page.protect.component
import mio.lock.kill.ui.common.toast.MioToasterHolder
import mio.lock.kill.ui.miuix.page.whitelist.component.MiuixWhitelistItem
import mio.lock.kill.ui.miuix.page.whitelist.component.MiuixWhitelistImportDialog
import mio.lock.kill.ui.miuix.page.whitelist.component.MiuixWhitelistExportDialog
import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.AppSelectorActivity
import mio.lock.kill.MyApplication
import mio.lock.kill.ui.common.viewmodel.whitelist.WhitelistViewModel
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixWhitelistSection(
    modifier: Modifier = Modifier,
    viewModel: WhitelistViewModel = viewModel()
) {
    val colorScheme = MiuixTheme.colorScheme
    val context = MyApplication.instance ?: return

    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val iconCache by viewModel.iconCache.collectAsStateWithLifecycle()

    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportText by remember { mutableStateOf("") }

    val filtered = remember(apps, searchQuery) {
        if (searchQuery.isEmpty()) apps
        else apps.filter {
            it.appName.contains(searchQuery, ignoreCase = true) ||
            it.packageName.contains(searchQuery, ignoreCase = true)
        }
    }

    val multiSelectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data ?: return@rememberLauncherForActivityResult
            val packagesJson = data.getStringExtra(AppSelectorActivity.RESULT_PACKAGE_NAMES)
            if (!packagesJson.isNullOrEmpty()) {
                val pkgs = packagesJson.split(",").filter { it.isNotEmpty() }
                if (pkgs.isNotEmpty()) {
                    viewModel.add(pkgs)
                    MioToasterHolder.success("已添加 ${pkgs.size} 个应用")
                }
            }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(0.dp)
    ) {
        Column {
            // ===== 标题行（点击展开/折叠）=====
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "白名单",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "(${apps.size})",
                    fontSize = 14.sp,
                    color = colorScheme.onSurface.copy(alpha = 0.5f)
                )

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = {
                        exportText = apps.joinToString("\n") { it.packageName }
                        showExportDialog = true
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Outlined.Upload,
                        "导出",
                        tint = colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { showImportDialog = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Outlined.Download,
                        "导入",
                        tint = colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = {
                        val intent = Intent(context, AppSelectorActivity::class.java)
                        intent.putExtra(AppSelectorActivity.EXTRA_MODE, AppSelectorActivity.MODE_MULTI)
                        multiSelectLauncher.launch(intent)
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Filled.Add,
                        "添加",
                        tint = colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(Modifier.width(4.dp))

                Icon(
                    imageVector = if (expanded)
                        Icons.Filled.KeyboardArrowUp
                    else
                        Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "折叠" else "展开",
                    tint = colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.size(20.dp)
                )
            }

            // ===== 展开内容 =====
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp)
                ) {
                    // 搜索框
                    TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = "搜索应用名或包名",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Search,
                                "搜索",
                                tint = colorScheme.onSurface.copy(alpha = 0.5f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )

                    Spacer(Modifier.height(8.dp))

                    if (filtered.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (searchQuery.isEmpty()) "暂无白名单应用"
                                else "未找到匹配项",
                                fontSize = 14.sp,
                                color = colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            filtered.forEach { app ->
                                MiuixWhitelistItem(
                                    app = app,
                                    icon = iconCache[app.packageName],
                                    onRemove = { viewModel.remove(app.packageName) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 导入/导出对话框
    if (showImportDialog) {
        MiuixWhitelistImportDialog(
            onImport = { pkgs ->
                if (pkgs.isNotEmpty()) {
                    viewModel.add(pkgs)
                    MioToasterHolder.success("已导入 ${pkgs.size} 个应用")
                }
                showImportDialog = false
            },
            onDismiss = { showImportDialog = false }
        )
    }

    if (showExportDialog) {
        MiuixWhitelistExportDialog(
            exportText = exportText,
            onDismiss = { showExportDialog = false }
        )
    }
}
