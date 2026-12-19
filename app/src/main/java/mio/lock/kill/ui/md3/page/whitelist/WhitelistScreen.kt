package mio.lock.kill.ui.md3.page.whitelist
import mio.lock.kill.ui.common.toast.MioToasterHolder

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.AppSelectorActivity
import mio.lock.kill.MyApplication
import mio.lock.kill.ui.common.viewmodel.whitelist.WhitelistViewModel
import mio.lock.kill.ui.md3.page.whitelist.component.WhitelistEmptyState
import mio.lock.kill.ui.md3.page.whitelist.component.WhitelistExportDialog
import mio.lock.kill.ui.md3.page.whitelist.component.WhitelistImportDialog
import mio.lock.kill.ui.md3.page.whitelist.component.WhitelistItem
import mio.lock.kill.ui.md3.page.whitelist.component.WhitelistTopBar

@Composable
fun WhitelistScreen(
    modifier: Modifier = Modifier,
    viewModel: WhitelistViewModel = viewModel()
) {
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val iconCache by viewModel.iconCache.collectAsStateWithLifecycle()
    val context = MyApplication.instance ?: return

    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var exportText by remember { mutableStateOf("") }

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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        WhitelistTopBar(
            onExport = {
                exportText = apps.joinToString("\n") { it.packageName }
                showExportDialog = true
            },
            onImport = { showImportDialog = true },
            onAdd = {
                val intent = Intent(context, AppSelectorActivity::class.java)
                intent.putExtra(AppSelectorActivity.EXTRA_MODE, AppSelectorActivity.MODE_MULTI)
                multiSelectLauncher.launch(intent)
            }
        )

        if (apps.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                WhitelistEmptyState()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(apps, key = { it.packageName }) { app ->
                    WhitelistItem(
                        app = app,
                        icon = iconCache[app.packageName],
                        onRemove = { viewModel.remove(app.packageName) }
                    )
                }
            }
        }
    }

    if (showExportDialog) {
        WhitelistExportDialog(
            exportText = exportText,
            onDismiss = { showExportDialog = false }
        )
    }

    if (showImportDialog) {
        WhitelistImportDialog(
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
}
