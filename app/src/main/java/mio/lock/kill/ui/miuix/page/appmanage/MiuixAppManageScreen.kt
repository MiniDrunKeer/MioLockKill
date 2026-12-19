package mio.lock.kill.ui.miuix.page.appmanage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.ui.common.viewmodel.appmanage.AppFilter
import mio.lock.kill.ui.common.viewmodel.appmanage.AppManageViewModel
import mio.lock.kill.ui.miuix.page.appmanage.component.MiuixAppManageItem
import mio.lock.kill.ui.miuix.page.selector.component.MiuixFilterChip
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun MiuixAppManageScreen(
    onBack: () -> Unit,
    onToast: (String) -> Unit
) {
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

    val allVisibleSelected = apps.isNotEmpty() && apps.all { it.packageName in selected }
    val colorScheme = MiuixTheme.colorScheme
    val scrollBehavior = MiuixScrollBehavior()

    Scaffold(
        topBar = {
            TopAppBar(
                title = if (selected.isNotEmpty()) "已选 ${selected.size} 项" else "应用管理",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    if (selected.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                if (allVisibleSelected) vm.deselectVisible()
                                else vm.selectAllVisible()
                            },
                            text = if (allVisibleSelected) "取消全选" else "全选"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .scrollEndHaptic()
                    .overScrollVertical()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(vertical = 8.dp),
                overscrollEffect = null
            ) {
                item {
                    TextField(
                        value = search,
                        onValueChange = { vm.setSearchQuery(it) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        label = "搜索应用...",
                        useLabelAsPlaceholder = true,
                        singleLine = true
                    )
                }

                item {
                    SmallTitle(
                        "过滤",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(AppFilter.entries) { f ->
                            MiuixFilterChip(
                                label = f.label,
                                selected = filter == f,
                                onClick = { vm.setFilter(f) }
                            )
                        }
                        item {
                            MiuixFilterChip(
                                label = "系统应用",
                                selected = showSystemApps,
                                onClick = { vm.setShowSystemApps(!showSystemApps) }
                            )
                        }
                    }
                }

                item {
                    SmallTitle(
                        "应用列表（${apps.size}）",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                if (apps.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "没有找到应用",
                                color = colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                } else {
                    items(apps, key = { it.packageName }) { app ->
                        MiuixAppManageItem(
                            appName = app.appName,
                            packageName = app.packageName,
                            isSystem = app.isSystem,
                            isSelected = app.packageName in selected,
                            isFrozen = app.packageName in frozen,
                            isSuspended = app.packageName in suspended,
                            icon = icons[app.packageName],
                            onClick = { vm.toggleSelection(app.packageName) }
                        )
                    }
                }

                item { Spacer(Modifier.size(16.dp)) }
            }

            if (selected.isNotEmpty()) {
                Surface(
                    color = colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(
                            "已选 ${selected.size} 个",
                            style = MiuixTheme.textStyles.main,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val s = selected.toList()
                            val actions = listOf<Pair<String, () -> Unit>>(
                                "冻结" to { vm.batchFreeze(s); onToast("冻结完成") },
                                "解冻" to { vm.batchUnfreeze(s); onToast("解冻完成") },
                                "挂起" to { vm.batchSuspend(s); onToast("挂起完成") },
                                "解挂" to { vm.batchUnsuspend(s); onToast("解挂完成") },
                                "隐藏" to { vm.batchHide(s); onToast("隐藏完成") },
                                "解隐" to { vm.batchUnhide(s); onToast("解隐完成") },
                                "删除" to { vm.batchUninstall(s); onToast("删除完成") },
                                "强删" to { vm.batchForceUninstall(s); onToast("强删完成") },
                                "恢复" to { vm.batchRestoreNormal(s); onToast("已恢复") }
                            )
                            items(actions) { (label, action) ->
                                Button(
                                    onClick = action,
                                    enabled = !busy,
                                    cornerRadius = 12.dp
                                ) { Text(label) }
                            }
                        }
                    }
                }
            }
        }
    }
}
