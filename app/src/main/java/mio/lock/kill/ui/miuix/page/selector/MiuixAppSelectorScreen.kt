package mio.lock.kill.ui.miuix.page.selector

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.ui.common.viewmodel.selector.AppInfo
import mio.lock.kill.ui.common.viewmodel.selector.AppSelectorViewModel
import mio.lock.kill.ui.common.viewmodel.selector.SortType
import mio.lock.kill.ui.miuix.page.selector.component.MiuixAppListItem
import mio.lock.kill.ui.miuix.page.selector.component.MiuixFilterChip
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixAppSelectorScreen(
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

    val colorScheme = MiuixTheme.colorScheme

    val allVisibleSelected = remember(filteredApps, selectedApps) {
        filteredApps.isNotEmpty() && filteredApps.all { it.packageName in selectedApps }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = if (isMultiSelect) "选择多个应用" else "选择应用",
                navigationIcon = {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    if (isMultiSelect) {
                        TextButton(
                            onClick = {
                                if (allVisibleSelected) viewModel.clearSelection()
                                else viewModel.selectAllVisible()
                            },
                            text = if (allVisibleSelected) "取消全选" else "全选"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colorScheme.surface)
        ) {
            TextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                label = "搜索应用...",
                useLabelAsPlaceholder = true,
                singleLine = true
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SortType.entries.forEach { sort ->
                    MiuixFilterChip(
                        label = sort.label,
                        selected = sortType == sort,
                        onClick = { viewModel.setSortType(sort) }
                    )
                }

                Spacer(Modifier.weight(1f))

                MiuixFilterChip(
                    label = "系统应用",
                    selected = showSystemApps,
                    onClick = { viewModel.toggleShowSystemApps() }
                )

                IconButton(
                    onClick = { viewModel.toggleOrder() },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isDescending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                        contentDescription = null,
                        tint = colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (isLoading) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "正在加载应用列表...",
                            fontSize = 14.sp,
                            color = colorScheme.onSurfaceVariantSummary
                        )
                    }
                } else if (filteredApps.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Outlined.Apps,
                            null,
                            tint = colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "没有找到应用",
                            fontSize = 14.sp,
                            color = colorScheme.onSurfaceVariantSummary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            MiuixAppListItem(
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

            if (isMultiSelect && selectedApps.isNotEmpty()) {
                Surface(
                    color = colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "已选择 ${selectedApps.size} 个",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val selected = filteredApps.filter { it.packageName in selectedApps }
                                onResult(selected)
                            },
                            cornerRadius = 12.dp
                        ) {
                            Text("确认", fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}