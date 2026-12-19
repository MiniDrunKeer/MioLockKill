package mio.lock.kill.ui.md3.page.aianalyze.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mio.lock.kill.core.aianalyze.ai.AiApiType
import mio.lock.kill.core.aianalyze.ai.AiClientFactory
import mio.lock.kill.core.aianalyze.ai.AiProvider
import mio.lock.kill.core.aianalyze.provider.AiProviderPresets
import mio.lock.kill.core.aianalyze.provider.AiProviderStore
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiProviderDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(AiProviderStore.load(context)) }
    var activeId by remember { mutableStateOf(AiProviderStore.getActiveId(context)) }
    var editing by remember { mutableStateOf<AiProvider?>(null) }
    var showPresetPicker by remember { mutableStateOf(false) }

    if (editing != null) {
        AiProviderEditDialog(
            initial = editing!!,
            onSave = { p ->
                val exists = list.any { it.id == p.id }
                if (exists) AiProviderStore.update(context, p)
                else AiProviderStore.add(context, p)
                list = AiProviderStore.load(context)
                editing = null
            },
            onDismiss = { editing = null }
        )
    }

    if (showPresetPicker) {
        AlertDialog(
            onDismissRequest = { showPresetPicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("选择提供商") },
            text = {
                LazyColumn {
                    items(AiProviderPresets.all) { preset ->
                        ListItem(
                            headlineContent = { Text(preset.name, fontWeight = FontWeight.Medium) },
                            supportingContent = {
                                if (preset.baseUrl.isNotBlank())
                                    Text(preset.baseUrl, style = MaterialTheme.typography.bodySmall)
                            },
                            modifier = Modifier.clickable {
                                showPresetPicker = false
                                editing = AiProviderPresets.toProvider(preset, "")
                            }
                        )
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresetPicker = false }) { Text("取消") }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AI 提供商", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = { showPresetPicker = true }) {
                    Icon(Icons.Filled.Add, "添加")
                }
            }
        },
        text = {
            if (list.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "还没有配置 AI 提供商\n点右上角 + 添加",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(list, key = { it.id }) { p ->
                        ProviderCard(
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        }
    )
}

@Composable
private fun ProviderCard(
    provider: AiProvider,
    active: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (active) colorScheme.primaryContainer
            else colorScheme.surfaceContainer
        ),
        onClick = onSelect
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = active, onClick = onSelect)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    provider.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    provider.model.ifBlank { "（未设置模型）" },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) colorScheme.onPrimaryContainer
                    else colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, "编辑")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, "删除", tint = colorScheme.error)
            }
        }
    }
}

@Composable
private fun AiProviderEditDialog(
    initial: AiProvider,
    onSave: (AiProvider) -> Unit,
    onDismiss: () -> Unit,
) {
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
        AlertDialog(
            onDismissRequest = { showModelPicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("选择模型") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(modelList) { m ->
                        ListItem(
                            headlineContent = { Text(m) },
                            modifier = Modifier.clickable {
                                model = m
                                showModelPicker = false
                            }
                        )
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showModelPicker = false }) { Text("取消") }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("编辑提供商", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = type == AiApiType.OPENAI_COMPAT,
                        onClick = { type = AiApiType.OPENAI_COMPAT },
                        label = { Text("OpenAI 兼容") }
                    )
                    Spacer(Modifier.width(8.dp))
                    FilterChip(
                        selected = type == AiApiType.CLAUDE,
                        onClick = { type = AiApiType.CLAUDE },
                        label = { Text("Claude") }
                    )
                }
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("模型") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                loadingModels = true
                                testResult = null
                                val p = initial.copy(
                                    name = name, baseUrl = baseUrl, apiKey = apiKey,
                                    model = model, type = type
                                )
                                val r = AiClientFactory.create(p).listModels()
                                loadingModels = false
                                r.fold(
                                    onSuccess = { models ->
                                        if (models.isEmpty()) {
                                            testResult = "✗ 未返回任何模型"
                                        } else {
                                            modelList = models
                                            showModelPicker = true
                                        }
                                    },
                                    onFailure = { testResult = "✗ 拉取模型失败：${it.message}" }
                                )
                            }
                        },
                        enabled = !loadingModels && baseUrl.isNotBlank() && apiKey.isNotBlank()
                    ) {
                        if (loadingModels) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("拉取")
                        }
                    }
                }

                if (testResult != null) {
                    Text(
                        testResult!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testResult!!.startsWith("✓")) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(
                    onClick = {
                        scope.launch {
                            testing = true
                            testResult = "测试中…"
                            val p = initial.copy(
                                name = name, baseUrl = baseUrl, apiKey = apiKey,
                                model = model, type = type
                            )
                            val r = AiClientFactory.create(p).testConnection()
                            testResult = r.fold(
                                onSuccess = { "✓ 连接成功" },
                                onFailure = { "✗ ${it.message}" }
                            )
                            testing = false
                        }
                    },
                    enabled = !testing && baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()
                ) { Text(if (testing) "测试中…" else "测试") }
                TextButton(
                    onClick = {
                        onSave(
                            initial.copy(
                                id = if (initial.id.isBlank()) UUID.randomUUID().toString() else initial.id,
                                name = name, baseUrl = baseUrl, apiKey = apiKey,
                                model = model, type = type
                            )
                        )
                    },
                    enabled = name.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
                ) { Text("保存") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
