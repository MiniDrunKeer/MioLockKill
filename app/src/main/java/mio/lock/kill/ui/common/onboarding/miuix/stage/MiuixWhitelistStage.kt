package mio.lock.kill.ui.common.onboarding.miuix.stage

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

// 定义数据结构，附带图标
data class AppData(
    val packageName: String,
    val appName: String,
    val icon: ImageBitmap?
)

@Composable
fun MiuixWhitelistStage(
    onCanNext: (Boolean) -> Unit,
    onWhitelistChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val colorScheme = MiuixTheme.colorScheme
    var allApps by remember { mutableStateOf<List<AppData>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        onCanNext(true)
        val prefs = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
        selected = prefs.getStringSet("user_whitelist", emptySet()) ?: emptySet()
        onWhitelistChanged(selected.isNotEmpty())
        
        // 异步加载应用列表和图标
        allApps = withContext(Dispatchers.IO) { loadUserApps(context) }
        loading = false
    }

    LaunchedEffect(selected) {
        val prefs = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("user_whitelist", selected).apply()
        onWhitelistChanged(selected.isNotEmpty())
    }

    val filtered = remember(query, allApps) {
        if (query.isBlank()) allApps
        else allApps.filter {
            it.appName.contains(query, true) || it.packageName.contains(query, true)
        }
    }

    val allFilteredSelected = filtered.isNotEmpty() && filtered.all { selected.contains(it.packageName) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text("添加白名单", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "把不想被拦截的 App 加进白名单，避免误伤。已选 ${selected.size} 个。",
            fontSize = 14.sp,
            color = colorScheme.onSurface.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(12.dp))

        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = "搜索应用"
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "共 ${filtered.size} 个",
                fontSize = 12.sp,
                color = colorScheme.onSurface.copy(alpha = 0.6f)
            )
            TextButton(
                text = if (allFilteredSelected) "取消全选" else "全选",
                onClick = {
                    selected = if (allFilteredSelected) {
                        selected - filtered.map { it.packageName }.toSet()
                    } else {
                        selected + filtered.map { it.packageName }
                    }
                },
                minWidth = 0.dp
            )
        }

        Spacer(Modifier.height(8.dp))

        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            selected = if (selected.contains(app.packageName)) selected - app.packageName
                            else selected + app.packageName
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                state = if (selected.contains(app.packageName)) ToggleableState.On
                                else ToggleableState.Off,
                                onClick = {
                                    selected = if (selected.contains(app.packageName)) selected - app.packageName
                                    else selected + app.packageName
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            
                            // ★ 显示软件图标
                            if (app.icon != null) {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = app.appName,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(Modifier.width(12.dp))
                            }
                            
                            Column(Modifier.weight(1f)) {
                                Text(app.appName, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    app.packageName,
                                    fontSize = 12.sp,
                                    color = colorScheme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 读取已安装的用户应用列表，并获取图标
 */
private fun loadUserApps(context: Context): List<AppData> {
    return try {
        val pm = context.packageManager
        pm.getInstalledApplications(0)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
            .map { info ->
                val name = pm.getApplicationLabel(info).toString()
                // 将 Drawable 转为 ImageBitmap
                val icon = try {
                    info.loadIcon(pm)?.toBitmap(72, 72)?.asImageBitmap()
                } catch (e: Exception) {
                    null
                }
                AppData(
                    packageName = info.packageName,
                    appName = name,
                    icon = icon
                )
            }
            .sortedBy { it.appName.lowercase() }
    } catch (e: Exception) {
        emptyList()
    }
}