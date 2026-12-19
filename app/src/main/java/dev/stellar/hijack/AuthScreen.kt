package dev.stellar.hijack

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap

@Composable
fun AuthScreen(viewModel: HomeViewModel, onShowActionDialog: (AppItem) -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.loadApps(context) }

    if (state.isLoadingApps) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else if (state.apps.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { 
            Text("暂无授权应用", color = MaterialTheme.colorScheme.onSurfaceVariant) 
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                placeholder = { Text("搜索应用名或包名") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "清空")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )

            val filteredApps = state.apps.filter {
                it.label.contains(searchQuery, ignoreCase = true) || 
                it.info.packageName.contains(searchQuery, ignoreCase = true)
            }
            
            // 区分 Stellar 和 Shizuku
            val stellarApps = filteredApps.filter { !it.isShizuku }
            val shizukuApps = filteredApps.filter { it.isShizuku }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Stellar 分组
                if (stellarApps.isNotEmpty()) {
                    item { GroupHeader("Stellar 应用", MaterialTheme.colorScheme.primary) }
                    items(stellarApps, key = { "stellar_${it.info.packageName}" }) { app ->
                        AuthAppCard(app) { onShowActionDialog(app) }
                    }
                }
                
                // Shizuku 分组
                if (shizukuApps.isNotEmpty()) {
                    item { 
                        Spacer(Modifier.height(16.dp))
                        GroupHeader("Shizuku 兼容应用", MaterialTheme.colorScheme.secondary) 
                    }
                    items(shizukuApps, key = { "shizuku_${it.info.packageName}" }) { app ->
                        AuthAppCard(app) { onShowActionDialog(app) }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun GroupHeader(title: String, color: Color) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
    )
}

@Composable
fun AuthAppCard(app: AppItem, onClick: () -> Unit) {
    val context = LocalContext.current
    val icon = remember(app.info.packageName) {
        runCatching { context.packageManager.getApplicationIcon(app.info.packageName).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick), 
        shape = RoundedCornerShape(20.dp), 
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Image(bitmap = icon, contentDescription = app.label, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))
            } else {
                Surface(modifier = Modifier.size(44.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {}
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(app.info.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = when (app.state) { 1 -> "已授权"; 2 -> "已拒绝"; else -> "待询问" }, 
                color = when (app.state) { 1 -> MaterialTheme.colorScheme.primary; 2 -> MaterialTheme.colorScheme.error; else -> MaterialTheme.colorScheme.onSurfaceVariant }, 
                fontWeight = FontWeight.Bold, 
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}