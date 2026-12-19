package mio.lock.kill.ui.md3.page.aianalyze

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.ui.common.aianalyze.AiAppFilter
import mio.lock.kill.ui.common.aianalyze.AiAppSort
import mio.lock.kill.ui.common.aianalyze.AiAppPickerViewModel
import mio.lock.kill.ui.md3.page.aianalyze.component.AiAppPickerItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAppPickerScreen(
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("选择要分析的 App", fontWeight = FontWeight.SemiBold)
                        Text(
                            "共 ${list.size} 个",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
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
            OutlinedTextField(
                value = query,
                onValueChange = { vm.setQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("搜索应用名或包名") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(AiAppFilter.entries.toList()) { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { vm.setFilter(f) },
                        label = { Text(f.label) }
                    )
                }
                item {
                    FilterChip(
                        selected = showSystem,
                        onClick = { vm.setShowSystem(!showSystem) },
                        label = { Text("系统应用") }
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
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(AiAppSort.entries.toList()) { s ->
                    AssistChip(
                        onClick = { vm.setSort(s) },
                        label = { Text(s.label) },
                        colors = if (sort == s)
                            AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        else AssistChipDefaults.assistChipColors()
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
                    Text(
                        "没有符合条件的应用",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    items(list, key = { it.packageName }) { app ->
                        AiAppPickerItem(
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
