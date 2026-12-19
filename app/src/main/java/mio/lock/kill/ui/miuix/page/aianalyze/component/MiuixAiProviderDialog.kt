package mio.lock.kill.ui.miuix.page.aianalyze.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import mio.lock.kill.core.aianalyze.ai.AiApiType
import mio.lock.kill.core.aianalyze.ai.AiClientFactory
import mio.lock.kill.core.aianalyze.ai.AiProvider
import mio.lock.kill.core.aianalyze.provider.AiProviderPresets
import mio.lock.kill.core.aianalyze.provider.AiProviderStore
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.util.UUID

@Composable
fun MiuixAiProviderDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colorScheme = MiuixTheme.colorScheme
    var list by remember { mutableStateOf(AiProviderStore.load(context)) }
    var activeId by remember { mutableStateOf(AiProviderStore.getActiveId(context)) }
    var editing by remember { mutableStateOf<AiProvider?>(null) }
    var showPresetPicker by remember { mutableStateOf(false) }

    if (editing != null) {
        MiuixAiProviderEditDialog(
            initial = editing!!,
            onSave = { p ->
                if (list.any { it.id == p.id }) AiProviderStore.update(context, p)
                else AiProviderStore.add(context, p)
                list = AiProviderStore.load(context)
                editing = null
            },
            onDismiss = { editing = null }
        )
    }

    if (showPresetPicker) {
        WindowDialog(
            show = true,
            title = "选择提供商",
            onDismissRequest = { showPresetPicker = false }
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp).padding(16.dp)
            ) {
                items(AiProviderPresets.all) { preset ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showPresetPicker = false
                                editing = AiProviderPresets.toProvider(preset, "")
                            }
                            .padding(vertical = 12.dp)
                    ) {
                        Text(preset.name, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        if (preset.baseUrl.isNotBlank()) {
                            Text(preset.baseUrl, fontSize = 12.sp, color = colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    WindowDialog(
        show = true,
        title = "AI 提供商",
        onDismissRequest = onDismiss
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("已配置（${list.size}）", fontSize = 14.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { showPresetPicker = true }) {
                    Icon(Icons.Filled.Add, "添加", tint = colorScheme.primary)
                }
            }

            if (list.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("还没有配置，点右上角 + 添加", fontSize = 13.sp, color = colorScheme.onSurface.copy(alpha = 0.6f))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(list, key = { it.id }) { p ->
                        MiuixProviderCard(
                            provider = p,
                            active = activeId == p.id,
                            onSelect = {
                                activeId = p.id
                                AiProviderStore.setActiveId(context, p.id)
                            },
                            onEdit = { editing = p },
                            onDelete = {
                                AiProviderStore.delete(context, p.id)
                                list = AiProviderStore.load(context)
                                if (activeId == p.id) activeId = null
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp
            ) { Text("完成") }
        }
    }
}

@Composable
private fun MiuixProviderCard(
    provider: AiProvider,
    active: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colorScheme = MiuixTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), onClick = onSelect) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                state = if (active) ToggleableState.On else ToggleableState.Off,
                onClick = onSelect
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(provider.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    provider.model.ifBlank { "（未设置模型）" },
                    fontSize = 12.sp,
                    color = colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, "编辑", tint = colorScheme.primary)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, "删除", tint = colorScheme.error)
            }
        }
    }
}

@Composable
private fun MiuixAiProviderEditDialog(
    initial: AiProvider,
    onSave: (AiProvider) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MiuixTheme.colorScheme
    var name by remember { mutableStateOf(initial.name) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var apiKey by remember { mutableStateOf(initial.apiKey) }
    var model by remember { mutableStateOf(initial.model) }
    var type by remember { mutableStateOf(initial.type) }
    var testing by remember { mutableStateOf(false) }
    var loadingModels by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var modelList by remember { mutableStateOf<List<String>>(emptyList()) }
    var showModelPicker by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    if (showModelPicker) {
        WindowDialog(
            show = true,
            title = "选择模型",
            onDismissRequest = { showModelPicker = false }
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp).padding(16.dp)
            ) {
                items(modelList) { m ->
                    Text(
                        m,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { model = m; showModelPicker = false }
                            .padding(vertical = 12.dp)
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    WindowDialog(
        show = true,
        title = "编辑提供商",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextField(value = name, onValueChange = { name = it }, label = "名称", singleLine = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    state = if (type == AiApiType.OPENAI_COMPAT) ToggleableState.On else ToggleableState.Off,
                    onClick = { type = AiApiType.OPENAI_COMPAT }
                )
                Text("OpenAI 兼容", fontSize = 13.sp)
                Spacer(Modifier.width(12.dp))
                Checkbox(
                    state = if (type == AiApiType.CLAUDE) ToggleableState.On else ToggleableState.Off,
                    onClick = { type = AiApiType.CLAUDE }
                )
                Text("Claude", fontSize = 13.sp)
            }
            TextField(value = baseUrl, onValueChange = { baseUrl = it }, label = "Base URL", singleLine = true)
            TextField(value = apiKey, onValueChange = { apiKey = it }, label = "API Key", singleLine = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    TextField(value = model, onValueChange = { model = it }, label = "模型", singleLine = true)
                }
                Spacer(Modifier.width(8.dp))
                TextButton(
                    text = if (loadingModels) "…" else "拉取",
                    onClick = {
                        scope.launch {
                            loadingModels = true
                            testResult = null
                            val p = initial.copy(name = name, baseUrl = baseUrl, apiKey = apiKey, model = model, type = type)
                            val r = AiClientFactory.create(p).listModels()
                            loadingModels = false
                            r.fold(
                                onSuccess = { models ->
                                    if (models.isEmpty()) testResult = "未返回任何模型"
                                    else { modelList = models; showModelPicker = true }
                                },
                                onFailure = { testResult = "拉取失败：${it.message}" }
                            )
                        }
                    },
                    enabled = !loadingModels && baseUrl.isNotBlank() && apiKey.isNotBlank()
                )
            }
            if (testResult != null) {
                Text(
                    testResult!!,
                    fontSize = 12.sp,
                    color = if (testResult!!.startsWith("✓")) colorScheme.primary else colorScheme.error
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    text = if (testing) "测试中…" else "测试",
                    onClick = {
                        scope.launch {
                            testing = true
                            testResult = "测试中…"
                            val p = initial.copy(name = name, baseUrl = baseUrl, apiKey = apiKey, model = model, type = type)
                            val r = AiClientFactory.create(p).testConnection()
                            testResult = r.fold({ "✓ 连接成功" }, { "✗ ${it.message}" })
                            testing = false
                        }
                    },
                    enabled = !testing && baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()
                )
                TextButton(
                    text = "保存",
                    onClick = {
                        onSave(initial.copy(
                            id = if (initial.id.isBlank()) UUID.randomUUID().toString() else initial.id,
                            name = name, baseUrl = baseUrl, apiKey = apiKey, model = model, type = type
                        ))
                    },
                    enabled = name.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
                )
                TextButton(text = "取消", onClick = onDismiss)
            }
        }
    }
}
