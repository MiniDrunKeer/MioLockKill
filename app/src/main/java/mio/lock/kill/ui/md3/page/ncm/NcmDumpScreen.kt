package mio.lock.kill.ui.md3.page.ncm

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.ncm.NcmDecryptor
import mio.lock.kill.core.ncm.NcmRepository
import java.io.File

/**
 * NCM 格式转换（ncmdump）。
 *
 * 解密算法移植自 taurusxin/ncmdump：
 * https://github.com/taurusxin/ncmdump
 * 仅供学习参考，禁止用于非法用途。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NcmDumpScreen(onToast: (String) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { NcmRepository.init(context) }

    val prefs = remember { context.getSharedPreferences("ncm_prefs", android.content.Context.MODE_PRIVATE) }

    var srcDir by remember {
        mutableStateOf(prefs.getString("src_dir", NcmRepository.DEFAULT_DIR) ?: NcmRepository.DEFAULT_DIR)
    }
    var outDir by remember {
        mutableStateOf(prefs.getString("out_dir", NcmRepository.DEFAULT_OUT) ?: NcmRepository.DEFAULT_OUT)
    }

    var songs by remember { mutableStateOf<List<NcmRepository.SongItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var decrypting by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("") }
    var overallProgress by remember { mutableStateOf(0f) }
    var zipping by remember { mutableStateOf(false) }
    var zipProgress by remember { mutableStateOf(0f) }
    var zipText by remember { mutableStateOf("") }
    var showClearMenu by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var clearTarget by remember { mutableStateOf("out") }
    var clearInput by remember { mutableStateOf(false) }

    var decrypted by remember { mutableStateOf<Map<String, File>>(emptyMap()) }
    var selectMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var showOutDirDialog by remember { mutableStateOf(false) }
    var outDirInput by remember { mutableStateOf(outDir) }

    fun refresh() {
        loading = true
        scope.launch {
            val (list, done) = withContext(Dispatchers.IO) {
                val l = NcmRepository.scan(File(srcDir))
                // 从输出目录反查已解密的文件，保证重启后状态不丢
                val d = NcmRepository.scanDecrypted(l, File(outDir))
                l to d
            }
            songs = list
            // 合并：磁盘上已有的优先，保留本次会话中刚解密的记录
            decrypted = done + decrypted
            loading = false
        }
    }

    LaunchedEffect(srcDir, outDir) { refresh() }

    // 目录选择器（SAF）
    val pickDir = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val path = runCatching { uri.path }.getOrNull()
        // SAF 返回的是 /tree/primary:xxx，转成真实路径
        val real = path?.let { p ->
            val idx = p.indexOf(":", "/tree/".length)
            if (idx >= 0) {
                val volume = p.substring("/tree/".length, idx)
                val rel = p.substring(idx + 1)
                val base = if (volume == "primary") "/storage/emulated/0" else "/storage/$volume"
                if (rel.isBlank()) base else "$base/$rel"
            } else null
        }
        if (real != null && File(real).isDirectory) {
            srcDir = real
            prefs.edit().putString("src_dir", real).apply()
            onToast("已切换到：$real")
        } else {
            onToast("无法解析该目录路径")
        }
    }

    fun startBatchDecrypt() {
        val targets = songs.filter { it.isNcm && it.file.name !in decrypted }
        if (targets.isEmpty()) {
            onToast("没有待解密的 NCM 文件")
            return
        }
        decrypting = true
        overallProgress = 0f
        scope.launch {
            var done = 0
            val out = withContext(Dispatchers.IO) {
                NcmRepository.decryptAll(
                    items = targets,
                    outDir = File(outDir),
                    onItemStart = { item ->
                        scope.launch { progressText = "正在解密：${item.title}" }
                    },
                    onItemProgress = { item, read, total ->
                        val pct = if (total > 0) read.toFloat() / total else 0f
                        scope.launch {
                            overallProgress = (done + pct) / targets.size
                            progressText = "${item.title}  ${(pct * 100).toInt()}%"
                        }
                    },
                    onItemDone = { item, file, err ->
                        done++
                        if (file != null) {
                            scope.launch {
                                decrypted = decrypted + (item.file.name to file)
                                overallProgress = done.toFloat() / targets.size
                            }
                        } else if (err != null) {
                            scope.launch { onToast("${item.title} 失败：$err") }
                        }
                    }
                )
            }
            decrypting = false
            progressText = ""
            overallProgress = 0f
            onToast(if (out.isEmpty()) "没有成功解密的文件" else "完成，共 ${out.size} 个文件")
        }
    }

    fun shareFiles(files: List<File>, asZip: Boolean) {
        if (files.isEmpty()) {
            onToast("没有可分享的文件")
            return
        }
        scope.launch {
            val payload: File? = if (asZip) {
                zipping = true
                zipProgress = 0f
                zipText = "准备打包…"
                val r = withContext(Dispatchers.IO) {
                    runCatching {
                        val z = File(context.cacheDir, "ncm_share_${System.currentTimeMillis()}.zip")
                        NcmRepository.zipFiles(
                            files = files,
                            zipFile = z,
                            onProgress = { done, total ->
                                val p = if (total > 0) done.toFloat() / total else 1f
                                // 回调在 IO 线程，切回主线程更新状态
                                scope.launch {
                                    zipProgress = p
                                    zipText = "正在打包 ${(p * 100).toInt()}%  " +
                                            "(${formatSize(done)} / ${formatSize(total)})"
                                }
                            }
                        )
                    }.getOrElse {
                        onToast("打包失败：${it.message}")
                        null
                    }
                }
                zipping = false
                zipText = ""
                r
            } else files.first()

            val shareList = if (asZip) listOfNotNull(payload) else files
            if (shareList.isEmpty()) return@launch

            try {
                val uris = shareList.map { f ->
                    mio.lock.kill.MyFileProvider.getUriForFile(context, f)
                }
                val type = if (asZip) "application/zip" else "audio/*"
                val intent = if (uris.size == 1) {
                    Intent(Intent.ACTION_SEND).apply {
                        this.type = type
                        putExtra(Intent.EXTRA_STREAM, uris[0])
                    }
                } else {
                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        this.type = type
                        putExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                    }
                }
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(
                    Intent.createChooser(intent, if (asZip) "分享压缩包" else "分享")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: Throwable) {
                // 关键：把失败原因显示出来，不再静默
                onToast("分享失败：${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    val selectedFiles = remember(selected, songs, decrypted) {
        selected.mapNotNull { name ->
            decrypted[name] ?: songs.firstOrNull { it.file.name == name }?.file
        }
    }

    Scaffold(
        floatingActionButton = {
            if (selectMode && selected.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExtendedFloatingActionButton(
                        onClick = { shareFiles(selectedFiles, asZip = true) },
                        icon = { Icon(Icons.Default.Archive, null) },
                        text = { Text("压缩分享") },
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                    ExtendedFloatingActionButton(
                        onClick = { shareFiles(selectedFiles, asZip = false) },
                        icon = { Icon(Icons.Default.Share, null) },
                        text = { Text("分享 ${selected.size} 项") },
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 140.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectMode) {
                        Text(
                            "已选 ${selected.size} 首",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            selectMode = false
                            selected = emptySet()
                        }) { Text("取消") }
                    } else {
                        Text(
                            "NCM 转换",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { refresh() }) { Text("刷新") }
                        Box {
                            IconButton(onClick = { showClearMenu = true }) {
                                Icon(
                                    Icons.Default.DeleteSweep, "清理",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showClearMenu,
                                onDismissRequest = { showClearMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("清空输出目录") },
                                    onClick = {
                                        showClearMenu = false
                                        clearTarget = "out"
                                        clearInput = false
                                        showClearConfirm = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("清空输入目录") },
                                    onClick = {
                                        showClearMenu = false
                                        clearTarget = "in"
                                        clearInput = true
                                        showClearConfirm = true
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 目录卡片
            if (!selectMode) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            // 源目录
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.MusicNote, null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("音乐目录", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        srcDir,
                                        fontSize = 10.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { pickDir.launch(null) }) { Text("更改") }
                            }
                            HorizontalDivider(
                                Modifier.padding(vertical = 6.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                            // 输出目录
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.FolderOpen, null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("输出目录", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        outDir,
                                        fontSize = 10.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = {
                                    outDirInput = outDir
                                    showOutDirDialog = true
                                }) { Text("编辑") }
                            }
                        }
                    }
                }
            }

            // 大按钮区
            if (!selectMode) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { startBatchDecrypt() },
                            enabled = !decrypting && !loading,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            if (decrypting) {
                                CircularProgressIndicator(
                                    Modifier.size(20.dp), strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(12.dp))
                                Text("解密中…", fontSize = 16.sp)
                            } else {
                                Icon(Icons.Default.Archive, null, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("全部解密", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                selectMode = true
                                selected = songs.map { it.file.name }.toSet()
                            },
                            enabled = songs.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Default.Share, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("选择并分享", fontSize = 15.sp)
                        }
                    }
                }
            }

            // 进度
            if (decrypting && overallProgress > 0f) {
                item {
                    Column {
                        LinearProgressIndicator(
                            progress = { overallProgress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            progressText,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 压缩打包进度
            if (zipping) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Archive, null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    zipText.ifEmpty { "正在打包…" },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { zipProgress },
                                modifier = Modifier.fillMaxWidth().height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = MaterialTheme.colorScheme.tertiary,
                                trackColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                            )
                        }
                    }
                }
            }

            // 统计
            if (!selectMode && songs.isNotEmpty()) {
                item {
                    val ncmCount = songs.count { it.isNcm }
                    Text(
                        "共 ${songs.size} 个 · NCM $ncmCount · 已解密 ${decrypted.size}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }

            if (loading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }

            // NCM 列表
            val ncmSongs = songs.filter { it.isNcm }
            val audioSongs = songs.filter { !it.isNcm }
            if (ncmSongs.isNotEmpty()) {
                item {
                    SectionLabel("NCM 文件（${ncmSongs.size}）")
                }
                items(ncmSongs, key = { "ncm_${it.file.absolutePath}" }) { song ->
                    SongRow(
                        song = song,
                        decryptedFile = decrypted[song.file.name],
                        selectMode = selectMode,
                        selected = selected.contains(song.file.name),
                        onClick = {
                            if (selectMode) {
                                selected = if (selected.contains(song.file.name)) {
                                    selected - song.file.name
                                } else {
                                    selected + song.file.name
                                }
                            } else {
                                val exist = decrypted[song.file.name]
                                if (exist != null) {
                                    shareFiles(listOf(exist), false)
                                } else {
                                    scope.launch {
                                        decrypting = true
                                        progressText = "解密：${song.title}"
                                        val f = withContext(Dispatchers.IO) {
                                            runCatching {
                                                NcmDecryptor.dump(song.file, File(outDir))
                                            }.getOrNull()
                                        }
                                        decrypting = false
                                        progressText = ""
                                        if (f != null) {
                                            decrypted = decrypted + (song.file.name to f)
                                            onToast("已解密：${f.name}")
                                        } else {
                                            onToast("解密失败")
                                        }
                                    }
                                }
                            }
                        },
                        onLongClick = {
                            selectMode = true
                            selected = selected + song.file.name
                        }
                    )
                }
            }

            // 普通音频列表
            if (audioSongs.isNotEmpty()) {
                item {
                    SectionLabel("音频文件（${audioSongs.size}）")
                }
                items(audioSongs, key = { "aud_${it.file.absolutePath}" }) { song ->
                    SongRow(
                        song = song,
                        decryptedFile = null,
                        selectMode = selectMode,
                        selected = selected.contains(song.file.name),
                        onClick = {
                            if (selectMode) {
                                selected = if (selected.contains(song.file.name)) {
                                    selected - song.file.name
                                } else {
                                    selected + song.file.name
                                }
                            } else {
                                shareFiles(listOf(song.file), false)
                            }
                        },
                        onLongClick = {
                            selectMode = true
                            selected = selected + song.file.name
                        }
                    )
                }
            }

            // 说明
            item {
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("解密算法移植自 ncmdump", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "项目地址：https://github.com/taurusxin/ncmdump",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "⚠ 仅供学习参考，禁止用于非法用途",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }

    // 输出目录编辑对话框
    if (showOutDirDialog) {
        AlertDialog(
            onDismissRequest = { showOutDirDialog = false },
            title = { Text("设置输出目录") },
            text = {
                Column {
                    OutlinedTextField(
                        value = outDirInput,
                        onValueChange = { outDirInput = it },
                        label = { Text("目录路径") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = false
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "默认：${NcmRepository.DEFAULT_OUT}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = outDirInput.trim()
                    if (p.isBlank()) {
                        onToast("路径不能为空")
                        return@TextButton
                    }
                    outDir = p
                    prefs.edit().putString("out_dir", p).apply()
                    showOutDirDialog = false
                    onToast("输出目录已更新")
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = {
                    outDirInput = NcmRepository.DEFAULT_OUT
                }) { Text("恢复默认") }
            }
        )
    }
    // 清空确认
    if (showClearConfirm) {
        val isOut = clearTarget == "out"
        val dir = if (isOut) File(outDir) else File(srcDir)
        val st = remember(dir, showClearConfirm) {
            NcmRepository.stats(dir)
        }
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            icon = {
                Icon(
                    Icons.Default.DeleteSweep, null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(if (isOut) "清空输出目录？" else "清空输入目录？") },
            text = {
                Column {
                    Text(
                        dir.absolutePath,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "该目录共 ${st.fileCount} 个文件，${formatSize(st.totalBytes)}",
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (isOut) "将删除全部 ${st.audioCount} 个音频文件及其他文件，此操作不可恢复。"
                        else "⚠ 将删除源目录中的 ${st.audioCount} 个音频文件和 NCM 文件，包括你下载的原文件，此操作不可恢复。",
                        fontSize = 12.sp,
                        color = if (isOut) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    scope.launch {
                        val n = withContext(Dispatchers.IO) {
                            NcmRepository.clearDir(dir, onlyAudio = false)
                        }
                        if (isOut) {
                            decrypted = emptyMap()
                        }
                        refresh()
                        onToast("已删除 $n 个文件")
                    }
                }) {
                    Text("确认清空", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongRow(
    song: NcmRepository.SongItem,
    decryptedFile: File?,
    selectMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 封面
            NcmCover(song = song)

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        song.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (song.isNcm) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.Lock, "加密",
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        if (song.artist.isNotBlank()) append(song.artist)
                        if (song.album.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(song.album)
                        }
                        if (isEmpty()) append(song.file.name)
                    },
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        append(formatDuration(song.durationSec))
                        if (song.bitrate > 0) append(" · ${song.bitrate}kbps")
                        if (song.format.isNotBlank()) append(" · ${song.format}")
                        append(" · ${formatSize(song.sizeBytes)}")
                    },
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (decryptedFile != null) {
                Icon(
                    Icons.Default.CheckCircle, "已解密",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            } else if (selectMode) {
                Checkbox(checked = selected, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun NcmCover(song: NcmRepository.SongItem) {
    val bmp by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        song.coverFile
    ) {
        value = withContext(Dispatchers.IO) {
            song.coverFile?.takeIf { it.exists() }?.let {
                runCatching {
                    android.graphics.BitmapFactory.decodeFile(it.absolutePath)
                }.getOrNull()
            }
        }
    }

    Box(
        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                Icons.Default.MusicNote, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

private fun formatDuration(sec: Int): String {
    if (sec <= 0) return "--:--"
    return "%d:%02d".format(sec / 60, sec % 60)
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> "%.1fMB".format(bytes / 1024.0 / 1024)
    bytes >= 1024 -> "%.0fKB".format(bytes / 1024.0)
    else -> "${bytes}B"
}
