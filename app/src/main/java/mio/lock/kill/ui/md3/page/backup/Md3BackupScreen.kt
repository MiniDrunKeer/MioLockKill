package mio.lock.kill.ui.md3.page.backup

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.backup.BackupManager
import mio.lock.kill.core.backup.DiagnosisReport
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Md3BackupScreen(
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val colorScheme = MaterialTheme.colorScheme

    var includeWorkDir by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var diagnosis by remember { mutableStateOf<String?>(null) }
    var showDiagnosis by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var lastBackupFile by remember { mutableStateOf<File?>(null) }
    var showPathDialog by remember { mutableStateOf(false) }

    val filePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val result = withContext(Dispatchers.IO) {
                    try {
                        val tmp = File(context.cacheDir, "import.miobak")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            tmp.outputStream().use { input.copyTo(it) }
                        }
                        BackupManager.import(context, tmp, merge = true)
                    } catch (e: Exception) { null }
                }
                busy = false
                onToast(result?.message ?: "导入失败")
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("导入配置") },
            text = { Text("将覆盖现有配置（AI 提供商保留）。确定继续？") },
            confirmButton = {
                TextButton(onClick = {
                    showImportDialog = false
                    filePicker.launch(arrayOf("*/*"))
                }) { Text("选择文件") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("取消") }
            }
        )
    }

    if (showPathDialog && lastBackupFile != null) {
        AlertDialog(
            onDismissRequest = { showPathDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("备份已保存") },
            text = {
                Column {
                    Text("路径：", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        lastBackupFile!!.absolutePath,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "大小：${"%.1f".format(lastBackupFile!!.length() / 1024.0 / 1024.0)} MB",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(lastBackupFile!!.absolutePath))
                    onToast("已复制路径")
                    showPathDialog = false
                }) { Text("复制路径") }
            },
            dismissButton = {
                TextButton(onClick = { showPathDialog = false }) { Text("关闭") }
            }
        )
    }

    if (showDiagnosis && diagnosis != null) {
        AlertDialog(
            onDismissRequest = { showDiagnosis = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("诊断报告") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(diagnosis!!, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiagnosis = false }) { Text("关闭") }
            },
            dismissButton = {
                TextButton(onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, diagnosis)
                    }
                    context.startActivity(Intent.createChooser(intent, "分享诊断报告"))
                }) { Text("分享") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("备份与恢复", fontWeight = FontWeight.SemiBold) },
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
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(4.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("导出配置", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "把白名单、设置、主题等所有配置打包成一个备份文件。\n不包含 AI 提供商的 API Key。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = includeWorkDir,
                            onCheckedChange = { includeWorkDir = it },
                            enabled = !busy
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("包含工作目录 /storage/emulated/0/MioLockKill/")
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                busy = true
                                val result = withContext(Dispatchers.IO) {
                                    try { BackupManager.export(context, includeWorkDir) }
                                    catch (e: Exception) { null }
                                }
                                busy = false
                                if (result != null) {
                                    lastBackupFile = result.file
                                    showPathDialog = true
                                } else {
                                    onToast("导出失败")
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Download, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (busy) "处理中…" else "导出备份")
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("导入配置", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "从备份文件恢复配置。当前配置会被覆盖（AI 提供商保留）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { showImportDialog = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Upload, null)
                        Spacer(Modifier.width(8.dp))
                        Text("选择备份文件导入")
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("诊断报告", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "生成一份设备/权限/配置/拦截历史的文本报告，方便排查问题。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                diagnosis = withContext(Dispatchers.IO) { DiagnosisReport.build(context) }
                                showDiagnosis = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Info, null)
                        Spacer(Modifier.width(8.dp))
                        Text("生成诊断报告")
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
