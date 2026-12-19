package mio.lock.kill.ui.md3.page.iapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.iapp.IappApkParser
import mio.lock.kill.core.iapp.IappWebClient
import java.io.File
import java.util.zip.ZipFile

/**
 * iApp 静态解密工作台（在线版）。
 *
 * 解密由外部服务完成（开源版本不包含后台），
 * 本地负责选取 APK、上传与结果落盘。
 */

/** 解密产物输出根目录 */
private val OUTPUT_ROOT = File("/storage/emulated/0/MioLockKill/iAppDecrypt")

/** 是否已获得「所有文件访问权限」，决定能否直写公共目录 */
private fun hasAllFilesAccess(context: android.content.Context): Boolean {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return true
    return runCatching { android.os.Environment.isExternalStorageManager() }.getOrDefault(false)
}

/** 跳转到「所有文件访问权限」设置页 */
private fun requestAllFilesAccess(context: android.content.Context): Boolean = runCatching {
    context.startActivity(
        android.content.Intent(
            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            android.net.Uri.parse("package:${context.packageName}")
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    true
}.getOrElse {
    runCatching {
        context.startActivity(
            android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)
}

/** 可选解密模式，对应服务端 mode 参数 */
private enum class DecryptMode(val value: String, val label: String, val desc: String) {
    AUTO("auto", "自动", "依次尝试各种算法，成功率最高"),
    CURRENT("current", "新版", "仅用新版算法（current）"),
    LEGACY("legacy", "旧版", "仅用旧版算法（legacy）"),
    LEGACY4("legacy4", "V4", "仅用 V4 算法（legacy4）")
}

@Composable
fun IappDecryptScreen(onToast: (String) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apkPath by remember { mutableStateOf<String?>(null) }
    var apkName by remember { mutableStateOf("") }
    var extracting by remember { mutableStateOf(false) }
    var decrypting by remember { mutableStateOf(false) }

    var appName by remember { mutableStateOf("") }
    var versionName by remember { mutableStateOf("") }
    var packageName by remember { mutableStateOf("") }
    var versionCode by remember { mutableStateOf("") }
    var sok by remember { mutableStateOf("") }
    var dek by remember { mutableStateOf("") }
    var pwdKey by remember { mutableStateOf("") }
    var detectedMode by remember { mutableStateOf<String?>(null) }
    var decryptMode by remember { mutableStateOf(DecryptMode.AUTO) }
    var showModeMenu by remember { mutableStateOf(false) }

    var logs by remember { mutableStateOf<List<String>>(emptyList()) }
    var result by remember { mutableStateOf<IappWebClient.DecryptResult?>(null) }
    var outDirPath by remember { mutableStateOf<String?>(null) }

    fun log(s: String) {
        scope.launch { logs = logs + s }
    }

    val pickApk = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            extracting = true
            result = null
            logs = emptyList()
            try {
                val (path, name) = withContext(Dispatchers.IO) {
                    val dst = File(context.cacheDir, "iapp_input.apk")
                    context.contentResolver.openInputStream(uri)!!.use { input ->
                        dst.outputStream().use { input.copyTo(it) }
                    }
                    val dn = runCatching {
                        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                            val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (i >= 0 && c.moveToFirst()) c.getString(i) else null
                        }
                    }.getOrNull() ?: "input.apk"
                    dst.absolutePath to dn
                }
                apkPath = path
                apkName = name
                log("已载入：$name")

                // 先用本地解析，界面立刻有内容
                val local = withContext(Dispatchers.IO) { IappApkParser.parse(path) }
                appName = local.label ?: ""
                versionName = local.versionName ?: ""
                packageName = local.packageName ?: ""
                versionCode = local.versionCode?.toString() ?: ""
                sok = local.soKey ?: ""
                dek = local.dexKey?.toString() ?: ""

                // 再用服务端提取，覆盖为更准确的值
                log("向服务端提取参数…")
                val remote = withContext(Dispatchers.IO) {
                    IappWebClient.extractApk(File(path))
                }
                remote.onSuccess { p ->
                    p.appName?.let { appName = it }
                    p.versionName?.let { versionName = it }
                    p.packageName?.let { packageName = it }
                    p.versionCode?.let { versionCode = it }
                    p.sok?.let { sok = it }
                    p.dek?.let { dek = it }
                    p.detectedMode?.let { detectedMode = it }
                    log("服务端提取成功（模式 ${p.detectedMode ?: "未知"}）")
                }.onFailure {
                    log("服务端提取失败：${it.message}（可手动填写）")
                }
                onToast("参数已就绪")
            } catch (e: Throwable) {
                log("读取失败：${e.message}")
                onToast("读取 APK 失败")
            } finally {
                extracting = false
            }
        }
    }

    fun startDecrypt() {
        val path = apkPath
        if (path == null) {
            onToast("请先选择 APK")
            return
        }
        if (appName.isBlank() || versionName.isBlank() || packageName.isBlank() ||
            versionCode.isBlank() || dek.isBlank()
        ) {
            onToast("应用名 / 版本名 / 包名 / 版本号 / DexKey 不能为空")
            return
        }
        // 输出目录在公共存储，需要「所有文件访问权限」；没有就先引导申请
        if (!hasAllFilesAccess(context)) {
            logs = logs + "缺少「所有文件访问权限」，无法写入 ${OUTPUT_ROOT.absolutePath}"
            logs = logs + "已在设置页为你打开开关，授权后返回再点一次「开始解密」"
            if (!requestAllFilesAccess(context)) {
                logs = logs + "无法打开设置页，请手动到 系统设置 → 应用 → MioLockKill → 文件和媒体 → 允许管理所有文件"
            }
            onToast("请先授予文件访问权限")
            return
        }
        decrypting = true
        result = null
        logs = emptyList()

        scope.launch {
            try {
                val apk = File(path)
                val libSo = File(context.cacheDir, "iapp_lib.so")
                val nativeSoFile = File(context.cacheDir, "iapp_native.so")

                withContext(Dispatchers.IO) {
                    log("解出 assets/lib.so…")
                    ZipFile(apk).use { z ->
                        val e = z.getEntry("assets/lib.so")
                            ?: error("APK 中没有 assets/lib.so")
                        z.getInputStream(e).use { i -> libSo.outputStream().use { i.copyTo(it) } }

                        // 找一个原生库，优先 arm64-v8a
                        val nativeEntry = listOf(
                            "lib/arm64-v8a/libygsiyu.so",
                            "lib/armeabi-v7a/libygsiyu.so",
                            "lib/x86_64/libygsiyu.so",
                            "lib/x86/libygsiyu.so"
                        ).firstOrNull { z.getEntry(it) != null }
                        if (nativeEntry != null) {
                            log("解出 $nativeEntry…")
                            z.getInputStream(z.getEntry(nativeEntry)!!).use { i ->
                                nativeSoFile.outputStream().use { i.copyTo(it) }
                            }
                        }
                    }
                }

                val r = withContext(Dispatchers.IO) {
                    IappWebClient.decrypt(
                        libSo = libSo,
                        nativeSo = nativeSoFile.takeIf { it.exists() },
                        packageName = packageName.trim(),
                        versionName = versionName.trim(),
                        versionCode = versionCode.trim(),
                        appName = appName.trim(),
                        dek = dek.trim(),
                        sok = sok.trim().ifBlank { null },
                        signKey = null,
                        signB64 = null,
                        pwdKey = pwdKey.trim().ifBlank { null },
                        mode = decryptMode.value
                    ) { line -> log(line) }
                }

                r.onSuccess { res ->
                    result = res
                    if (res.ok) {
                        // 落盘到公共目录，方便用户直接在文件管理器里取用
                        val outRoot = File(OUTPUT_ROOT, packageName.trim())
                        var written = 0
                        var writeFail: String? = null
                        withContext(Dispatchers.IO) {
                            val ok = runCatching { outRoot.mkdirs() }.getOrNull() ?: outRoot.isDirectory
                            if (!outRoot.isDirectory) {
                                writeFail = "无法创建目录（可能需要存储权限）"
                                return@withContext
                            }
                            res.files.forEach { f ->
                                val safe = f.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                                runCatching { File(outRoot, safe).writeText(f.content) }
                                    .onSuccess { written++ }
                            }
                        }
                        if (written > 0) {
                            outDirPath = outRoot.absolutePath
                            log("已写出 $written 个文件到 ${outRoot.absolutePath}")
                        } else {
                            log("写入失败：${writeFail ?: "未知原因"}")
                            // 兜底写到应用私有目录
                            val fallback = File(
                                context.getExternalFilesDir(null) ?: context.filesDir,
                                "iapp_decrypt/${packageName.trim()}"
                            )
                            withContext(Dispatchers.IO) {
                                fallback.mkdirs()
                                res.files.forEach { f ->
                                    val safe = f.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                                    runCatching { File(fallback, safe).writeText(f.content) }
                                }
                            }
                            outDirPath = fallback.absolutePath
                            log("已改存到应用私有目录：${fallback.absolutePath}")
                        }
                        if (res.cacheHit) log("命中服务端缓存")
                        res.strategy["algorithm_family"]?.let { log("算法族：$it") }
                        onToast("解密完成，共 ${res.files.size} 个文件")
                    } else {
                        log("失败：${res.message}")
                        onToast("解密失败")
                    }
                }.onFailure {
                    log("请求异常：${it.message}")
                    onToast("请求失败")
                }
            } catch (e: Throwable) {
                log("异常：${e.javaClass.simpleName}: ${e.message}")
                onToast("解密失败")
            } finally {
                decrypting = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        item {
            Column {
                Text(
                    "iApp 静态解密",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "选择 iApp 打包的 APK，自动提取参数并还原源码",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 选 APK
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = { pickApk.launch(arrayOf("application/vnd.android.package-archive", "*/*")) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.FileOpen, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (apkName.isEmpty()) "选择 APK 文件" else apkName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (extracting) "正在提取参数…" else "点击选择",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (extracting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
        }

        // 参数
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "解密参数",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        detectedMode?.let {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    it,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))

                    ParamField("应用名 app_name", appName) { appName = it }
                    ParamField("版本名 version_name", versionName) { versionName = it }
                    ParamField("包名 package_name", packageName) { packageName = it }
                    ParamField("版本号 version_code", versionCode) { versionCode = it }
                    ParamField("sokey sok", sok, required = false) { sok = it }
                    ParamField("DexKey dek", dek) { dek = it }
                    ParamField("用户密码 pwd_key（可选）", pwdKey, required = false) { pwdKey = it }

                    Spacer(Modifier.height(4.dp))

                    // 解密模式
                    Box {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            onClick = { showModeMenu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("解密模式", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        decryptMode.desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    decryptMode.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showModeMenu,
                            onDismissRequest = { showModeMenu = false }
                        ) {
                            DecryptMode.entries.forEach { m ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                m.label,
                                                color = if (decryptMode == m)
                                                    MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                m.desc,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        decryptMode = m
                                        showModeMenu = false
                                    },
                                    leadingIcon = {
                                        if (decryptMode == m) {
                                            Icon(
                                                Icons.Default.CheckCircle, null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 按钮
        item {
            Button(
                onClick = { startDecrypt() },
                enabled = !decrypting && !extracting && apkPath != null,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (decrypting) {
                    CircularProgressIndicator(
                        Modifier.size(18.dp), strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("解密中…")
                } else {
                    Icon(Icons.Default.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text("开始解密", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        result?.let { r -> item { ResultCard(r, outDirPath) } }

        if (logs.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Terminal, null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("运行日志", style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.height(8.dp))
                        Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                            logs.forEach {
                                Text(
                                    it,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 来源标注
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Default.Info, null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            "解密服务由第三方提供",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "本功能调用 iapp.3434340.xyz 的公开 API 完成解密，" +
                                    "APK 中的 lib.so 与 libygsiyu.so 会上传至该服务。\n" +
                                    "解密结果保存至 /storage/emulated/0/MioLockKill/iAppDecrypt/\n" +
                                    "接口文档：${IappWebClient.API_DOC_URL}",
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ParamField(
    label: String,
    value: String,
    required: Boolean = true,
    onChange: (String) -> Unit
) {
    val empty = required && value.isBlank()
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = empty,
        supportingText = if (empty) {
            { Text("未提取到，请手动填写", fontSize = 11.sp) }
        } else null,
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    )
}

@Composable
private fun ResultCard(r: IappWebClient.DecryptResult, outDir: String?) {
    val ok = r.ok
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (ok) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                    null,
                    tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (ok) "解密成功" else "解密失败",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (r.cacheHit) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    ) {
                        Text(
                            "缓存",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (ok) {
                Text(
                    "共 ${r.files.size} 个文件" +
                            if (r.failed.isNotEmpty()) "，${r.failed.size} 个失败" else "",
                    style = MaterialTheme.typography.bodySmall
                )
                r.entryFile?.let {
                    Text("入口：$it", style = MaterialTheme.typography.bodySmall)
                }
                outDir?.let {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.FolderOpen, null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            it,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Text(
                    r.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
