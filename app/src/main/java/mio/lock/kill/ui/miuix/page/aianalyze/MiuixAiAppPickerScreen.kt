package mio.lock.kill.ui.miuix.page.aianalyze

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.ui.common.aianalyze.AiAppFilter
import mio.lock.kill.ui.common.aianalyze.AiAppSort
import mio.lock.kill.ui.common.aianalyze.AiAppPickerViewModel
import mio.lock.kill.ui.miuix.page.aianalyze.component.MiuixAiAppPickerItem
import mio.lock.kill.ui.miuix.page.selector.component.MiuixFilterChip
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack

@Composable
fun MiuixAiAppPickerScreen(
    onBack: () -> Unit,
    onPick: (packageName: String, appLabel: String) -> Unit,
) {
    val vm: AiAppPickerViewModel = viewModel()
    val list by vm.filtered.collectAsState()
    val loading by vm.loading.collectAsState()
    val query by vm.query.collectAsState()
    val filter by vm.filter.collectAsState()
    val sort by vm.sort.collectAsState()
    val showSystem by vm.showSystem.collectAsState()
    val colorScheme = MiuixTheme.colorScheme
    val scrollBehavior = MiuixScrollBehavior()

    Scaffold(
        topBar = {
            TopAppBar(
                title = "选择要分析的 App",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = colorScheme.onSurface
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
            TextField(
                value = query,
                onValueChange = { vm.setQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                label = "搜索应用名或包名",
                useLabelAsPlaceholder = true,
                singleLine = true
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(AiAppFilter.entries.toList()) { f ->
                    MiuixFilterChip(
                        label = f.label,
                        selected = filter == f,
                        onClick = { vm.setFilter(f) }
                    )
                }
                item {
                    MiuixFilterChip(
                        label = "系统应用",
                        selected = showSystem,
                        onClick = { vm.setShowSystem(!showSystem) }
                    )
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Text(
                        "排序：",
                        fontSize = 13.sp,
                        color = colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                items(AiAppSort.entries.toList()) { s ->
                    MiuixFilterChip(
                        label = s.label,
                        selected = sort == s,
                        onClick = { vm.setSort(s) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (loading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (list.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("没有符合条件的应用", color = colorScheme.onSurface.copy(alpha = 0.6f))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(list, key = { it.packageName }) { app ->
                        MiuixAiAppPickerItem(
                            app = app,
                            onClick = { onPick(app.packageName, app.appName) }
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}
