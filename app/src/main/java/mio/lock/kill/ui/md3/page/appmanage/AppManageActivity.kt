package mio.lock.kill.ui.md3.page.appmanage
import mio.lock.kill.ui.common.toast.MioToasterHolder
import mio.lock.kill.ui.common.toast.MioToasterHost

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.BaseActivity
import mio.lock.kill.ui.MiuixThemeManager
import mio.lock.kill.ui.UiStyle
import mio.lock.kill.ui.common.theme.AppThemeWrapper
import mio.lock.kill.ui.common.viewmodel.appmanage.AppManageViewModel
import mio.lock.kill.ui.md3.page.appmanage.component.AppManageBottomBar
import mio.lock.kill.ui.md3.page.appmanage.component.AppManageItem
import mio.lock.kill.ui.md3.page.appmanage.component.AppManageLoadingDialog
import mio.lock.kill.ui.md3.page.appmanage.component.AppManageTopBar
import mio.lock.kill.ui.md3.page.appmanage.component.ManageAction
import mio.lock.kill.ui.miuix.page.appmanage.MiuixAppManageScreen
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface

class AppManageActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val uiStyle by MiuixThemeManager.uiStyle.collectAsState()
            val context = LocalContext.current

            MioToasterHost {
            AppThemeWrapper {
                when (uiStyle) {
                    UiStyle.MD3 -> Md3Content(
                        onBack = { finish() },
                        onToast = { MioToasterHolder.show(it) }
                    )
                    UiStyle.MIUIX -> MiuixAppManageScreen(
                        onBack = { finish() },
                        onToast = { MioToasterHolder.show(it) }
                    )
                }
            }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Md3Content(onBack: () -> Unit, onToast: (String) -> Unit) {
        val vm: AppManageViewModel = viewModel()

        val apps by vm.filteredApps.collectAsStateWithLifecycle()
        val selected by vm.selectedApps.collectAsStateWithLifecycle()
        val search by vm.searchQuery.collectAsStateWithLifecycle()
        val filter by vm.filter.collectAsStateWithLifecycle()
        val showSystemApps by vm.showSystemApps.collectAsStateWithLifecycle()
        val icons by vm.iconCache.collectAsStateWithLifecycle()
        val busy by vm.busy.collectAsStateWithLifecycle()
        val frozen by vm.frozenSet.collectAsStateWithLifecycle()
        val suspended by vm.suspendedSet.collectAsStateWithLifecycle()
        val loading by vm.loadingState.collectAsStateWithLifecycle()

        val allVisibleSelected = apps.isNotEmpty() && apps.all { it.packageName in selected }

        Scaffold(
            topBar = {
                AppManageTopBar(
                    selectedCount = selected.size,
                    filter = filter,
                    searchQuery = search,
                    showSystemApps = showSystemApps,
                    allVisibleSelected = allVisibleSelected,
                    onBack = onBack,
                    onFilterChange = { vm.setFilter(it) },
                    onSearchChange = { vm.setSearchQuery(it) },
                    onShowSystemAppsChange = { vm.setShowSystemApps(it) },
                    onToggleSelectAll = {
                        if (allVisibleSelected) vm.deselectVisible()
                        else vm.selectAllVisible()
                    }
                )
            },
            bottomBar = {
                if (selected.isNotEmpty()) {
                    AppManageBottomBar(
                        selectedCount = selected.size,
                        busy = busy,
                        actions = listOf(
                            ManageAction(label = "冻结", onClick = { vm.batchFreeze(selected.toList()); onToast("冻结完成") }),
                            ManageAction(label = "解冻", onClick = { vm.batchUnfreeze(selected.toList()); onToast("解冻完成") }),
                            ManageAction(label = "挂起", onClick = { vm.batchSuspend(selected.toList()); onToast("挂起完成") }),
                            ManageAction(label = "解挂", onClick = { vm.batchUnsuspend(selected.toList()); onToast("解挂完成") }),
                            ManageAction(label = "隐藏", onClick = { vm.batchHide(selected.toList()); onToast("隐藏完成") }),
                            ManageAction(label = "解隐", onClick = { vm.batchUnhide(selected.toList()); onToast("解隐完成") }),
                            ManageAction(label = "删除", danger = true, onClick = { vm.batchUninstall(selected.toList()); onToast("删除完成") }),
                            ManageAction(label = "强删", danger = true, onClick = { vm.batchForceUninstall(selected.toList()); onToast("强删完成") }),
                            ManageAction(label = "恢复", onClick = { vm.batchRestoreNormal(selected.toList()); onToast("已恢复") })
                        )
                    )
                }
            }
        ) { padding ->
            PullToRefreshBox(
                isRefreshing = false,
                onRefresh = { vm.refreshAll() },
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    item {
                        // 分组容器：整组共用一块圆角底板，行与行之间只留分隔线
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column {
                                apps.forEachIndexed { index, app ->
                                    val isFirst = index == 0
                                    val isLast = index == apps.lastIndex
                                    val shape = RoundedCornerShape(
                                        topStart = if (isFirst) 24.dp else 0.dp,
                                        topEnd = if (isFirst) 24.dp else 0.dp,
                                        bottomStart = if (isLast) 24.dp else 0.dp,
                                        bottomEnd = if (isLast) 24.dp else 0.dp
                                    )
                                    AppManageItem(
                                        appName = app.appName,
                                        packageName = app.packageName,
                                        isSystem = app.isSystem,
                                        isSelected = app.packageName in selected,
                                        isFrozen = app.packageName in frozen,
                                        isSuspended = app.packageName in suspended,
                                        icon = icons[app.packageName],
                                        shape = shape,
                                        onClick = { vm.toggleSelection(app.packageName) }
                                    )
                                    if (!isLast) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 76.dp),
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
            }

        if (loading.loading && loading.total > 0) {
            AppManageLoadingDialog(
                message = loading.message,
                done = loading.done,
                total = loading.total
            )
        }
    }
}
