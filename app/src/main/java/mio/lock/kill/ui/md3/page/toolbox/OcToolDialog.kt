package mio.lock.kill.ui.md3.page.toolbox

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * OC Tool 的下载 / 安装对话框。
 *
 * 用一个圆形“水体”作为进度显示：水位随下载进度上升，
 * 顶部有两条相位不同的正弦波持续晃动，形成波浪进度条效果。
 */
@Composable
fun OcToolDialog(
    onDismiss: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var progress by remember { mutableStateOf<OcToolManager.Progress?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var cancelRequested by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var finishedFile by remember { mutableStateOf<File?>(null) }

    /** 是否在等用户去设置页授予「安装未知应用」权限 */
    var awaitingInstallPermission by remember { mutableStateOf(false) }

    // 从设置页返回后，若已授权则自动继续安装
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && awaitingInstallPermission) {
                awaitingInstallPermission = false
                if (OcToolManager.canInstallPackages(context)) {
                    if (OcToolManager.install(context)) {
                        onDismiss()
                    } else {
                        errorMessage = "已获得权限，但无法拉起安装程序" + (OcToolManager.lastError?.let { "：$it" } ?: "")
                    }
                } else {
                    errorMessage = "尚未获得「安装未知应用」权限，无法安装"
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 进入时读取已有断点，显示“可续传”
    var resumableBytes by remember { mutableStateOf(OcToolManager.downloadedBytes(context)) }

    val doneFraction = progress?.fraction ?: run {
        val total = progress?.total ?: 0L
        if (total > 0) (resumableBytes.toFloat() / total) else 0f
    }

    fun startDownload() {
        if (downloading) return
        cancelRequested = false
        errorMessage = null
        downloading = true
        scope.launch {
            val file = OcToolManager.download(
                context = context,
                onProgress = { progress = it },
                isCancelled = { cancelRequested }
            )
            downloading = false
            if (file != null) {
                finishedFile = file
                onToast("下载完成")
                // ★ 先检查「安装未知应用」权限，没有就引导用户去开
                if (!OcToolManager.canInstallPackages(context)) {
                    errorMessage = null
                    awaitingInstallPermission = true
                    if (!OcToolManager.requestInstallPermission(context)) {
                        awaitingInstallPermission = false
                        errorMessage = "无法打开安装权限设置页，请到 系统设置 → 应用 → MioLockKill → 安装未知应用 手动开启"
                    }
                    return@launch
                }
                if (OcToolManager.install(context)) {
                    onDismiss()
                } else {
                    errorMessage = "无法拉起安装程序" + (OcToolManager.lastError?.let { "：$it" } ?: "")
                }
            } else {
                resumableBytes = OcToolManager.downloadedBytes(context)
                if (cancelRequested) {
                    onToast("已暂停，下次可继续下载")
                } else {
                    val reason = OcToolManager.lastError
                    errorMessage = buildString {
                        append("下载失败")
                        if (!reason.isNullOrBlank()) append("：$reason")
                        append("\n已下载部分会保留，可直接重试续传")
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !downloading,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "OC Tool",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "由 枕梦栖渊 提供",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(20.dp))

                // ---------- 波浪进度 ----------
                WaveProgress(
                    fraction = if (progress?.fraction == 1f) 1f else {
                        progress?.fraction?.takeIf { it >= 0f } ?: run {
                            val total = progress?.total ?: 0L
                            if (total > 0) (resumableBytes.toFloat() / total).coerceIn(0f, 1f) else 0f
                        }
                    },
                    active = downloading
                )

                Spacer(Modifier.height(16.dp))

                // ---------- 状态文字 ----------
                val p = progress
                when {
                    awaitingInstallPermission -> {
                        Text("需要「安装未知应用」权限", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "已在设置页为你打开授权项，请选择「允许来自此来源的应用」，返回后会自动继续安装",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    p != null && !downloading && finishedFile != null ->
                        Text("下载完成", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    downloading && p != null -> {
                        val pctText = if (p.total > 0) "${(p.fraction * 100).toInt()}%" else "下载中"
                        Text(pctText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${OcToolManager.formatBytes(p.downloaded)} / " +
                                if (p.total > 0) OcToolManager.formatBytes(p.total) else "未知大小",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (p.speedBytesPerSec > 0) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${OcToolManager.formatBytes(p.speedBytesPerSec)}/s",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    downloading -> Text("正在连接服务器…", fontSize = 13.sp)
                    resumableBytes > 0 -> Text(
                        "上次下载到 ${OcToolManager.formatBytes(resumableBytes)}，可继续",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> Text(
                        "首次使用需下载安装包（约 19 MB）",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (errorMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        errorMessage!!,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(Modifier.height(20.dp))

                // ---------- 按钮 ----------
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (downloading) {
                        TextButton(onClick = { cancelRequested = true }) { Text("暂停") }
                    } else if (finishedFile != null && !OcToolManager.canInstallPackages(context)) {
                        // 已下载完但缺安装权限
                        TextButton(onClick = onDismiss) { Text("关闭") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            errorMessage = null
                            awaitingInstallPermission = true
                            if (!OcToolManager.requestInstallPermission(context)) {
                                awaitingInstallPermission = false
                                errorMessage = "无法打开设置页，请手动到 应用信息 → 安装未知应用 开启"
                            }
                        }) { Text("去授权") }
                    } else if (finishedFile != null) {
                        TextButton(onClick = onDismiss) { Text("关闭") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            if (OcToolManager.install(context)) onDismiss()
                            else errorMessage = "无法拉起安装程序" + (OcToolManager.lastError?.let { "：$it" } ?: "")
                        }) { Text("立即安装") }
                    } else {
                        TextButton(onClick = onDismiss) { Text("关闭") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { startDownload() }) {
                            Text(if (resumableBytes > 0 || errorMessage != null) "继续下载" else "下载并安装")
                        }
                    }
                }
            }
        }
    }
}

/**
 * 波浪式进度显示：圆形水体 + 顶部正弦波。
 */
@Composable
private fun WaveProgress(
    fraction: Float,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    // 第二条波相位偏移，速度略不同，避免看起来同步
    val phase2 by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase2"
    )

    // 让水位平滑上升
    var animatedFraction by remember { mutableStateOf(0f) }
    LaunchedEffect(fraction) {
        val target = fraction.coerceIn(0f, 1f)
        val steps = 18
        val start = animatedFraction
        for (i in 1..steps) {
            animatedFraction = start + (target - start) * i / steps
            delay(16)
        }
        animatedFraction = target
    }

    Box(
        modifier = modifier.size(150.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val radius = minOf(w, h) / 2f

            // 圆形裁剪区域
            val circle = Path().apply {
                addOval(
                    androidx.compose.ui.geometry.Rect(
                        center = Offset(w / 2, h / 2),
                        radius = radius
                    )
                )
            }

            // 底圈
            drawCircle(color = surfaceVariant, radius = radius, center = Offset(w / 2, h / 2))

            clipPath(circle) {
                // 水位：fraction 1 时完全充满
                val waterTop = h * (1f - animatedFraction)

                // 主波
                drawWave(
                    waveTop = waterTop,
                    amplitude = radius * 0.055f,
                    wavelength = w * 0.95f,
                    phase = phase,
                    color = primary.copy(alpha = 0.85f),
                    width = w,
                    height = h
                )
                // 副波（更浅，形成层次）
                drawWave(
                    waveTop = waterTop + radius * 0.03f,
                    amplitude = radius * 0.04f,
                    wavelength = w * 1.25f,
                    phase = phase2,
                    color = primary.copy(alpha = 0.45f),
                    width = w,
                    height = h
                )
            }
        }

        // 中央百分比
        val pct = (animatedFraction * 100).toInt()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$pct%",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = if (animatedFraction > 0.55f) onPrimary else MaterialTheme.colorScheme.onSurface
            )
            if (active) {
                Spacer(Modifier.height(2.dp))
                Text(
                    "下载中",
                    fontSize = 11.sp,
                    color = if (animatedFraction > 0.55f) onPrimary.copy(alpha = 0.85f)
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 画一条填充到画布底部的正弦波 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWave(
    waveTop: Float,
    amplitude: Float,
    wavelength: Float,
    phase: Float,
    color: Color,
    width: Float,
    height: Float
) {
    val path = Path()
    val steps = 48
    path.moveTo(0f, waveTop)
    for (i in 0..steps) {
        val x = width * i / steps
        val y = waveTop + amplitude * kotlin.math.sin(
            (2 * Math.PI * x / wavelength + phase).toFloat()
        )
        path.lineTo(x, y)
    }
    path.lineTo(width, height)
    path.lineTo(0f, height)
    path.close()

    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(color, color.copy(alpha = (color.alpha * 0.8f))),
            startY = waveTop,
            endY = height
        )
    )
}
