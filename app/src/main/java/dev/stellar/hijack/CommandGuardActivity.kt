package dev.stellar.hijack

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import mio.lock.kill.R
import mio.lock.kill.ui.ThemeManager
import mio.lock.kill.ui.ThemeMode
import mio.lock.kill.ui.common.theme.rememberAppColorScheme
import java.io.File

class CommandGuardActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val id = intent.getStringExtra("id")?.toLongOrNull()
            ?: intent.getLongExtra("id", -1L)
        val kind = intent.getStringExtra("kind") ?: "block"
        val pkg = intent.getStringExtra("packageName")
            ?: intent.getStringExtra("pkg")
            ?: "未知应用"
        val cmd = intent.getStringExtra("command")
            ?: intent.getStringExtra("cmd")
            ?: ""
        val reason = intent.getStringExtra("reason") ?: "命令已被拦截"
        val riskKind = intent.getStringExtra("riskKind") ?: "critical"
        val riskLevel = intent.getStringExtra("riskLevel") ?: "critical"
        val analysis = intent.getStringExtra("analysis") ?: ""

        Log.d("CommandGuard", "onCreate: id=$id, kind=$kind, pkg=$pkg")

        val appIcon = runCatching {
            packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg)

        setFinishOnTouchOutside(false)

        setContent {
            val themeSettings by ThemeManager.settings.collectAsState()
            val isDark = when (themeSettings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                else -> isSystemInDarkTheme()
            }
            MaterialTheme(colorScheme = rememberAppColorScheme(themeSettings, isDark)) {
                CommandGuardScreen(
                    kind = kind,
                    pkg = pkg,
                    appLabel = appLabel,
                    appIcon = appIcon,
                    cmd = cmd,
                    reason = reason,
                    riskKind = riskKind,
                    riskLevel = riskLevel,
                    analysis = analysis,
                    onResult = { result ->
                        Log.d("CommandGuard", "onResult: id=$id, result=$result")
                        writeResp(id, result)
                        finish()
                    }
                )
            }
        }
    }

    private fun writeResp(id: Long, result: String) {
        Log.d("CommandGuard", "writeResp: id=$id, result=$result")
        if (id <= 0) {
            Log.w("CommandGuard", "writeResp: id 无效，跳过")
            return
        }
        runCatching {
            val dir = File("/data/local/tmp/stellar_guard")
            if (!dir.exists()) dir.mkdirs()
            val resp = File(dir, "$id.resp")
            resp.writeText(result)
            runCatching {
                Runtime.getRuntime()
                    .exec(arrayOf("chmod", "0666", resp.absolutePath))
                    .waitFor()
            }
            Log.d("CommandGuard", "writeResp OK: ${resp.absolutePath}")
        }.onFailure {
            Log.e("CommandGuard", "writeResp 失败", it)
        }
    }
}

@Composable
internal fun CommandGuardScreen(
    kind: String,
    pkg: String,
    appLabel: String,
    appIcon: ImageBitmap?,
    cmd: String,
    reason: String,
    riskKind: String,
    riskLevel: String,
    analysis: String,
    onResult: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isConfirm = kind == "confirm"
    var visible by remember { mutableStateOf(false) }
    var rememberChoice by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { visible = true }

    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.85f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 420.dp)
                .scale(scale),
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 28.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.size(64.dp),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    if (appIcon != null) {
                        Image(
                            bitmap = appIcon,
                            contentDescription = appLabel,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                                .background(scheme.primaryContainer)
                        )
                    }
                    Image(
                        painter = painterResource(R.drawable.zakko),
                        contentDescription = null,
                        modifier = Modifier
                            .offset(x = 8.dp, y = 8.dp)
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }

                Text(
                    text = if (isConfirm) "危险命令待确认" else "命令已被拦截",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center
                )

                val riskLabel = when (riskLevel) {
                    "critical" -> "极高风险"
                    "high" -> "高风险"
                    "medium" -> "中风险"
                    "low" -> "低风险"
                    "unknown" -> "未知风险"
                    else -> "风险"
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = scheme.secondaryContainer
                ) {
                    Text(
                        text = "$riskLabel · $riskKind",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (pkg.isNotBlank()) {
                    Text(
                        text = if (appLabel != pkg) "$appLabel  ($pkg)" else pkg,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )
                }

                if (analysis.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = scheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = scheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = analysis,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onErrorContainer
                            )
                        }
                    }
                }

                if (cmd.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = scheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                    ) {
                        Text(
                            text = cmd,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }

                if (isConfirm) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { rememberChoice = !rememberChoice },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = rememberChoice,
                            onCheckedChange = { rememberChoice = it }
                        )
                        Text(
                            text = "以后都按此选择执行",
                            color = scheme.onSurface,
                            fontSize = 14.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GuardButton(
                            text = "放行",
                            container = scheme.primaryContainer,
                            content = scheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        ) {
                            onResult(if (rememberChoice) "ALLOW_REMEMBER" else "ALLOW")
                        }
                        GuardButton(
                            text = "拒绝",
                            container = scheme.errorContainer,
                            content = scheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        ) {
                            onResult(if (rememberChoice) "DENY_REMEMBER" else "DENY")
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        GroupButton(
                            text = "知道了",
                            topShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                            onClick = { onResult("ACKNOWLEDGED") }
                        )
                        Spacer(Modifier.height(1.dp))
                        GroupButton(
                            text = "以后不显示",
                            bottomShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                            onClick = { onResult("BLOCK_SILENT") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuardButton(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val s by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "btn"
    )
    Surface(
        onClick = {
            pressed = true
            onClick()
        },
        modifier = modifier.scale(s),
        shape = RoundedCornerShape(18.dp),
        color = container
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = content
            )
        }
    }
}

@Composable
private fun GroupButton(
    text: String,
    topShape: RoundedCornerShape? = null,
    bottomShape: RoundedCornerShape? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = when {
        topShape != null -> topShape
        bottomShape != null -> bottomShape
        else -> RoundedCornerShape(0.dp)
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "btnScale"
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .scale(scale)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        shape = shape,
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onPrimaryContainer
            )
        }
    }
}