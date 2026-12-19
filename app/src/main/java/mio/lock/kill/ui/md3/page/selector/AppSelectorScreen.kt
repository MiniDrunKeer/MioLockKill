package mio.lock.kill.ui.md3.page.selector

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.ui.common.viewmodel.selector.AppInfo
import mio.lock.kill.ui.common.viewmodel.selector.AppSelectorViewModel
import mio.lock.kill.ui.md3.page.selector.component.AppListItem
import mio.lock.kill.ui.md3.page.selector.component.AppSelectorBottomBar
import mio.lock.kill.ui.md3.page.selector.component.AppSelectorEmptyState
import mio.lock.kill.ui.md3.page.selector.component.AppSelectorTopBar

@Composable
fun AppSelectorScreen(
    isMultiSelect: Boolean = false,
    onResult: (List<AppInfo>) -> Unit,
    onCancel: () -> Unit,
    viewModel: AppSelectorViewModel = viewModel()
) {
    val filteredApps by viewModel.filteredApps.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortType by viewModel.sortType.collectAsStateWithLifecycle()
    val isDescending by viewModel.isDescending.collectAsStateWithLifecycle()
    val showSystemApps by viewModel.showSystemApps.collectAsStateWithLifecycle()
    val selectedApps by viewModel.selectedApps.collectAsStateWithLifecycle()
    val iconCache by viewModel.iconCache.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()

    val allVisibleSelected = remember(filteredApps, selectedApps) {
        filteredApps.isNotEmpty() && filteredApps.all { it.packageName in selectedApps }
    }

    Scaffold(
        topBar = {
            AppSelectorTopBar(
                isMultiSelect = isMultiSelect,
                searchQuery = searchQuery,
                sortType = sortType,
                isDescending = isDescending,
                showSystemApps = showSystemApps,
                allVisibleSelected = allVisibleSelected,
                onCancel = onCancel,
                onSearchChange = { viewModel.setSearchQuery(it) },
                onSortChange = { viewModel.setSortType(it) },
                onToggleOrder = { viewModel.toggleOrder() },
                onToggleSystemApps = { viewModel.toggleShowSystemApps() },
                onToggleSelectAll = {
                    if (allVisibleSelected) viewModel.clearSelection()
                    else viewModel.selectAllVisible()
                }
            )
        },
        bottomBar = {
            if (isMultiSelect && selectedApps.isNotEmpty()) {
                AppSelectorBottomBar(
                    selectedCount = selectedApps.size,
                    onConfirm = {
                        val selected = filteredApps.filter { it.packageName in selectedApps }
                        onResult(selected)
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            when {
                isLoading -> {
                    AppSelectorEmptyState(
                        isLoading = true,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                filteredApps.isEmpty() -> {
                    AppSelectorEmptyState(
                        isLoading = false,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            AppListItem(
                                app = app,
                                isSelected = app.packageName in selectedApps,
                                isMultiSelect = isMultiSelect,
                                icon = iconCache[app.packageName],
                                onClick = {
                                    if (isMultiSelect) {
                                        viewModel.toggleSelection(app.packageName)
                                    } else {
                                        onResult(listOf(app))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}