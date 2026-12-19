package mio.lock.kill.ui.miuix.page.backup

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.backup.BackupManager
import mio.lock.kill.core.backup.DiagnosisReport
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.io.File

@Composable
fun MiuixBackupScreen(
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val colorScheme = MiuixTheme.colorScheme
    val scrollBehavior = MiuixScrollBehavior()

    var includeWorkDir by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var diagnosis by remember { mutableStateOf<String?>(null) }
    var showDiagnosis by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var lastBackupFile by remember { mutableStateOf<File?>(null) }
    var showPathDialog by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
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
        WindowDialog(
            show = true,
            title = "导入配置",
            onDismissRequest = { showImportDialog = false }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("将覆盖现有配置（AI 提供商保留）。确定继续？", fontSize = 14.sp)
                Button(
                    onClick = { showImportDialog = false; filePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                ) { Text("选择文件") }
                TextButton(
                    text = "取消",
                    onClick = { showImportDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                )
            }
        }
    }

    if (showPathDialog && lastBackupFile != null) {
        WindowDialog(
            show = true,
            title = "备份已保存",
            onDismissRequest = { showPathDialog = false }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("路径：", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    lastBackupFile!!.absolutePath,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Text(
                    "大小：${"%.1f".format(lastBackupFile!!.length() / 1024.0 / 1024.0)} MB",
                    fontSize = 12.sp,
                    color = colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(lastBackupFile!!.absolutePath))
                        onToast("已复制路径")
                        showPathDialog = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                ) { Text("复制路径") }
                TextButton(
                    text = "关闭",
                    onClick = { showPathDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                )
            }
        }
    }

    if (showDiagnosis && diagnosis != null) {
        WindowDialog(
            show = true,
            title = "诊断报告",
            onDismissRequest = { showDiagnosis = false }
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp).verticalScroll(rememberScrollState())
                ) {
                    Text(diagnosis!!, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, diagnosis)
                        }
                        context.startActivity(Intent.createChooser(intent, "分享诊断报告"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                ) { Text("分享") }
                TextButton(
                    text = "关闭",
                    onClick = { showDiagnosis = false },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "备份与恢复",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = colorScheme.onSurface)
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

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("导出配置", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "把白名单、设置、主题等所有配置打包成一个备份文件。\n不包含 AI 提供商的 API Key。",
                        fontSize = 12.sp,
                        color = colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            state = if (includeWorkDir) ToggleableState.On else ToggleableState.Off,
                            onClick = { if (!busy) includeWorkDir = !includeWorkDir }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("包含工作目录 /storage/emulated/0/MioLockKill/", fontSize = 13.sp)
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
                                } else onToast("导出失败")
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        minWidth = 0.dp
                    ) { Text(if (busy) "处理中…" else "导出备份") }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("导入配置", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "从备份文件恢复配置。当前配置会被覆盖（AI 提供商保留）。",
                        fontSize = 12.sp,
                        color = colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { showImportDialog = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        minWidth = 0.dp
                    ) { Text("选择备份文件导入") }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("诊断报告", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "生成一份设备/权限/配置/拦截历史的文本报告，方便排查问题。",
                        fontSize = 12.sp,
                        color = colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                diagnosis = withContext(Dispatchers.IO) { DiagnosisReport.build(context) }
                                showDiagnosis = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minWidth = 0.dp
                    ) { Text("生成诊断报告") }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
