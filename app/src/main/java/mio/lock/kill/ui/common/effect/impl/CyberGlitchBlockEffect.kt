package mio.lock.kill.ui.common.effect.impl

import android.content.Context
import android.view.View
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import mio.lock.kill.ui.common.effect.BaseBlockEffect
import mio.lock.kill.ui.common.effect.BlockEffectType
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class CyberGlitchBlockEffect : BaseBlockEffect() {

    override val id: String = "cyber_glitch"
    override val displayName: String = "赛博故障"
    override val description: String = "青蓝品红故障 · 扫描线 · 数字乱码 · 冲击波"

    override fun buildOverlayView(
        context: Context,
        type: BlockEffectType,
        durationMs: Long
    ): View {
        val owner = currentLifecycleOwner() ?: error("LifecycleOwner null")

        return ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                CyberGlitchFullScreen(
                    type = type,
                    onClose = { dismiss() }
                )
            }
        }
    }
}

// ============================================================
// 颜色 / 数据
// ============================================================

private val CYAN = Color(0xFF00F0FF)
private val MAGENTA = Color(0xFFFF00A0)
private val LIME = Color(0xFF00FF88)
private val AMBER = Color(0xFFFFB300)

private enum class GlitchShape { SQUARE, CIRCLE, TRIANGLE, DIAMOND }

private data class GlitchBlock(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var size: Float,
    var life: Float,
    val maxLife: Float,
    val color: Color,
    val shape: GlitchShape,
    var rotation: Float,
    val rotSpeed: Float
)

private data class HexNode(
    val cx: Float,
    val cy: Float,
    var pulse: Float,
    val phase: Float,
    val color: Color
)

private data class Shockwave(
    val cx: Float,
    val cy: Float,
    var radius: Float,
    var alpha: Float,
    val color: Color,
    val speed: Float
)

private data class ScanLine(
    var y: Float,
    val speed: Float,
    var alpha: Float
)

private data class DigitalRain(
    var x: Float,
    var y: Float,
    val speed: Float,
    val chars: String,
    var life: Float
)

private data class CyberModeConfig(
    val primary: Color,
    val secondary: Color,
    val text: String,
    val sub: String,
    val glitchChar: String
)

// ============================================================
// 主 Composable
// ============================================================

@Composable
private fun CyberGlitchFullScreen(
    type: BlockEffectType,
    onClose: () -> Unit
) {
    val mode = when (type) {
        BlockEffectType.DELETE -> "delete"
        BlockEffectType.DISABLE -> "disable"
        BlockEffectType.FULL -> "full"
    }
    val cfg = remember(mode) {
        when (mode) {
            "disable" -> CyberModeConfig(AMBER, MAGENTA, "已禁用", "SYSTEM · DISABLED", "禁用")
            "full"    -> CyberModeConfig(LIME, CYAN, "已拦截", "SYSTEM · INTERCEPTED", "拦截")
            else      -> CyberModeConfig(CYAN, MAGENTA, "已拦截", "SYSTEM · INTERCEPTED", "拦截")
        }
    }

    var screenSize by remember { mutableStateOf(IntSize.Zero) }

    val blocks = remember { mutableStateListOf<GlitchBlock>() }
    val hexNodes = remember { mutableStateListOf<HexNode>() }
    val shockwaves = remember { mutableStateListOf<Shockwave>() }
    val scanLines = remember { mutableStateListOf<ScanLine>() }
    val digitalRain = remember { mutableStateListOf<DigitalRain>() }

    var glitchOffsetX by remember { mutableFloatStateOf(0f) }
    var glitchOffsetY by remember { mutableFloatStateOf(0f) }
    var glitchTrigger by remember { mutableIntStateOf(0) }

    var flashAlpha by remember { mutableFloatStateOf(0f) }
    var whiteNoiseSeed by remember { mutableIntStateOf(0) }

    var mainShown by remember { mutableStateOf(false) }
    var subShown by remember { mutableStateOf(false) }
    var decodeProgress by remember { mutableFloatStateOf(0f) }

    // 主循环
    LaunchedEffect(Unit) {
        var lastTime = 0L
        while (isActive) {
            val now = System.currentTimeMillis()
            if (lastTime == 0L) lastTime = now
            val dt = min((now - lastTime) / 1000f, 0.05f)
            lastTime = now

            if (screenSize != IntSize.Zero) {
                val w = screenSize.width.toFloat()
                val h = screenSize.height.toFloat()

                for (i in blocks.indices.reversed()) {
                    val b = blocks[i]
                    b.x += b.vx
                    b.y += b.vy
                    b.life -= dt * 2f
                    b.rotation += b.rotSpeed
                    if (b.life <= 0f) blocks.removeAt(i) else blocks[i] = b
                }

                for (i in hexNodes.indices) {
                    val n = hexNodes[i]
                    n.pulse = ((now / 1000f + n.phase) % 2f) / 2f
                    hexNodes[i] = n
                }

                for (i in shockwaves.indices.reversed()) {
                    val s = shockwaves[i]
                    s.radius += s.speed * dt * 60f
                    s.alpha = (1f - s.radius / (w * 0.8f)).coerceIn(0f, 1f)
                    if (s.alpha <= 0f) shockwaves.removeAt(i) else shockwaves[i] = s
                }

                for (i in scanLines.indices.reversed()) {
                    val s = scanLines[i]
                    s.y += s.speed
                    if (s.y > h) scanLines.removeAt(i) else scanLines[i] = s
                }
                if (Random.nextFloat() < 0.05f && scanLines.size < 8) {
                    scanLines.add(ScanLine(y = -20f, speed = 2f + Random.nextFloat() * 4f, alpha = 0.15f + Random.nextFloat() * 0.2f))
                }

                for (i in digitalRain.indices.reversed()) {
                    val r = digitalRain[i]
                    r.y += r.speed
                    r.life -= dt
                    if (r.y > h + 50f || r.life <= 0f) digitalRain.removeAt(i) else digitalRain[i] = r
                }
                if (Random.nextFloat() < 0.15f && digitalRain.size < 40) {
                    digitalRain.add(DigitalRain(
                        x = Random.nextFloat() * w,
                        y = -30f,
                        speed = 3f + Random.nextFloat() * 8f,
                        chars = randomBinary(Random.nextInt(4, 12)),
                        life = 2f + Random.nextFloat() * 2f
                    ))
                }

                if (Random.nextFloat() < 0.2f && blocks.size < 60) {
                    repeat(Random.nextInt(1, 3)) {
                        blocks.add(randomGlitchBlock(w, h, cfg))
                    }
                }

                if (Random.nextFloat() < 0.1f) {
                    glitchOffsetX = (Random.nextFloat() - 0.5f) * 30f
                    glitchOffsetY = (Random.nextFloat() - 0.5f) * 15f
                    glitchTrigger++
                } else {
                    glitchOffsetX *= 0.7f
                    glitchOffsetY *= 0.7f
                }

                whiteNoiseSeed = (whiteNoiseSeed + 1) % 1000
            }

            delay(16)
        }
    }

    // 初始爆发
    LaunchedEffect(screenSize) {
        if (screenSize == IntSize.Zero) return@LaunchedEffect
        val w = screenSize.width.toFloat()
        val h = screenSize.height.toFloat()

        flashAlpha = 1f
        androidx.compose.animation.core.Animatable(1f).animateTo(
            0f,
            tween(400, easing = LinearEasing)
        ) { flashAlpha = value }

        // 六边形矩阵
        val hexSize = 120f
        var x = -hexSize
        var row = 0
        while (x < w + hexSize) {
            var y = -hexSize
            while (y < h + hexSize) {
                hexNodes.add(HexNode(
                    cx = x + (if (row % 2 == 0) 0f else hexSize / 2f),
                    cy = y,
                    pulse = Random.nextFloat(),
                    phase = Random.nextFloat() * 2f,
                    color = if (Random.nextBoolean()) cfg.primary else cfg.secondary
                ))
                y += hexSize * 0.866f
            }
            x += hexSize
            row++
        }

        repeat(50) { blocks.add(randomGlitchBlock(w, h, cfg)) }

        shockwaves.add(Shockwave(w / 2f, h / 2f, 0f, 1f, cfg.primary, 12f))
        delay(150)
        shockwaves.add(Shockwave(w / 2f, h / 2f, 0f, 1f, cfg.secondary, 10f))
        delay(150)
        shockwaves.add(Shockwave(w / 2f, h / 2f, 0f, 1f, Color.White, 8f))

        delay(300)
        val steps = 30
        repeat(steps) {
            decodeProgress = (it + 1).toFloat() / steps
            delay(20)
        }
        mainShown = true
        delay(200)
        subShown = true
    }

    val mainScale by animateFloatAsState(
        targetValue = if (mainShown) 1f else 0.4f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "mainScale"
    )

    val subAlpha by animateFloatAsState(
        targetValue = if (subShown) 1f else 0f,
        animationSpec = tween(400, easing = LinearEasing),
        label = "subAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050810))
            .onSizeChanged { screenSize = it }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (screenSize != IntSize.Zero) {
                        shockwaves.add(Shockwave(
                            cx = offset.x, cy = offset.y,
                            radius = 0f, alpha = 1f,
                            color = if (Random.nextBoolean()) cfg.primary else cfg.secondary,
                            speed = 15f
                        ))
                        repeat(30) {
                            blocks.add(randomGlitchBlock(
                                screenSize.width.toFloat(),
                                screenSize.height.toFloat(),
                                cfg,
                                nearX = offset.x,
                                nearY = offset.y
                            ))
                        }
                        glitchTrigger++
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0 || h <= 0) return@Canvas

            drawRect(color = Color(0xFF0A1520), size = size)

            hexNodes.forEach { node ->
                val pulseAlpha = (0.08f + node.pulse * 0.25f)
                drawHexagon(
                    cx = node.cx + glitchOffsetX * 0.3f,
                    cy = node.cy + glitchOffsetY * 0.3f,
                    radius = 55f,
                    color = node.color.copy(alpha = pulseAlpha),
                    strokeWidth = 1.5f
                )
            }

            blocks.forEach { block ->
                val baseAlpha = block.life / block.maxLife
                drawGlitchShape(
                    block.copy(
                        x = block.x - glitchOffsetX * 0.5f,
                        y = block.y - glitchOffsetY * 0.5f
                    ),
                    Color(0xFFFF0000).copy(alpha = baseAlpha * 0.6f)
                )
                drawGlitchShape(
                    block.copy(
                        x = block.x + glitchOffsetX * 0.5f,
                        y = block.y + glitchOffsetY * 0.5f
                    ),
                    Color(0xFF00FFFF).copy(alpha = baseAlpha * 0.6f)
                )
                drawGlitchShape(block, block.color.copy(alpha = baseAlpha))
            }

            shockwaves.forEach { wave ->
                drawCircle(
                    color = wave.color.copy(alpha = wave.alpha * 0.8f),
                    radius = wave.radius,
                    center = Offset(wave.cx, wave.cy),
                    style = Stroke(width = 3f)
                )
                drawCircle(
                    color = wave.color.copy(alpha = wave.alpha * 0.3f),
                    radius = wave.radius * 0.85f,
                    center = Offset(wave.cx, wave.cy),
                    style = Stroke(width = 6f)
                )
            }

            scanLines.forEach { line ->
                drawLine(
                    color = Color(0xFF00F0FF).copy(alpha = line.alpha),
                    start = Offset(0f, line.y),
                    end = Offset(w, line.y),
                    strokeWidth = 2f
                )
                drawLine(
                    color = Color(0xFF00F0FF).copy(alpha = line.alpha * 0.2f),
                    start = Offset(0f, line.y - 10f),
                    end = Offset(w, line.y - 10f),
                    strokeWidth = 6f
                )
            }

            digitalRain.forEach { rain ->
                rain.chars.forEachIndexed { index, char ->
                    val y = rain.y + index * 22f
                    if (y < 0f || y > h) return@forEachIndexed
                    drawContext.canvas.nativeCanvas.apply {
                        val paint = android.graphics.Paint().apply {
                            color = android.graphics.Color.argb(
                                (200 * rain.life.coerceIn(0f, 1f)).toInt(),
                                0, 240, 255
                            )
                            textSize = 20f
                            typeface = android.graphics.Typeface.MONOSPACE
                        }
                        drawText(char.toString(), rain.x, y, paint)
                    }
                }
            }

            val noiseCount = 300
            for (i in 0 until noiseCount) {
                val nx = Random.nextFloat() * w
                val ny = Random.nextFloat() * h
                val alpha = Random.nextFloat() * 0.15f
                drawRect(
                    color = Color.White.copy(alpha = alpha),
                    topLeft = Offset(nx, ny),
                    size = Size(1.5f, 1.5f)
                )
            }

            if (Random.nextFloat() < 0.3f) {
                repeat(Random.nextInt(1, 4)) {
                    val y = Random.nextFloat() * h
                    val lineH = 1f + Random.nextFloat() * 4f
                    drawRect(
                        color = if (Random.nextBoolean()) cfg.primary.copy(alpha = 0.4f)
                        else cfg.secondary.copy(alpha = 0.4f),
                        topLeft = Offset(0f, y),
                        size = Size(w, lineH)
                    )
                }
            }
        }

        if (mainShown || decodeProgress > 0f) {
            Box(
                modifier = Modifier
                    .scale(mainScale)
                    .graphicsLayer {
                        translationX = glitchOffsetX * 1.5f
                        translationY = glitchOffsetY * 1.5f
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = cfg.text,
                    fontSize = 96.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = CYAN.copy(alpha = 0.7f),
                    modifier = Modifier
                        .offset(x = (-glitchOffsetX).dp * 1.5f, y = (-glitchOffsetY).dp * 1.5f)
                        .alpha((0.4f + decodeProgress * 0.6f))
                )
                Text(
                    text = cfg.text,
                    fontSize = 96.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = MAGENTA.copy(alpha = 0.7f),
                    modifier = Modifier
                        .offset(x = glitchOffsetX.dp * 1.5f, y = glitchOffsetY.dp * 1.5f)
                        .alpha((0.4f + decodeProgress * 0.6f))
                )
                Text(
                    text = if (decodeProgress < 1f) glitchDecode(cfg.text, cfg.glitchChar, decodeProgress)
                    else cfg.text,
                    fontSize = 96.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = Color.White,
                    style = androidx.compose.ui.text.TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(
                            color = cfg.primary,
                            offset = Offset.Zero,
                            blurRadius = 30f
                        )
                    )
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = 120.dp)
                .alpha(subAlpha)
        ) {
            Text(
                text = cfg.sub,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = cfg.primary,
                letterSpacing = 6.sp,
                textAlign = TextAlign.Center
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .alpha(0.7f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(cfg.primary)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "SYSTEM · ONLINE",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = cfg.primary
            )
        }

        Text(
            text = "// 目标已处理 · 进程已终止",
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = cfg.secondary.copy(alpha = 0.6f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
        )

        Text(
            text = buildString {
                append("> TARGET_LOCKED\n")
                append("> STATUS: ${cfg.text}\n")
                append("> TIME: ${System.currentTimeMillis() % 100000}\n")
                append("> PID: ${Random.nextInt(10000, 99999)}\n")
                append("> BY: MIO·KILLER")
            },
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = cfg.primary.copy(alpha = 0.5f),
            lineHeight = 16.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )

        if (flashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flashAlpha))
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(cfg.primary.copy(alpha = 0.15f))
                .border(1.5.dp, cfg.primary, CircleShape)
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "关闭",
                tint = cfg.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

// ============================================================
// 工具函数
// ============================================================

private fun randomBinary(len: Int): String {
    val chars = "01"
    return (0 until len).map { chars[Random.nextInt(chars.length)] }.joinToString("")
}

private fun glitchDecode(realText: String, glitchChar: String, progress: Float): String {
    return realText.mapIndexed { index, char ->
        val charProgress = (progress * realText.length).toInt()
        if (index < charProgress) char
        else if (Random.nextFloat() < 0.5f) glitchChar[0]
        else char
    }.joinToString("")
}

private fun randomGlitchBlock(
    w: Float,
    h: Float,
    cfg: CyberModeConfig,
    nearX: Float? = null,
    nearY: Float? = null
): GlitchBlock {
    val shapes = GlitchShape.values()
    val cx = nearX ?: (Random.nextFloat() * w)
    val cy = nearY ?: (Random.nextFloat() * h)
    return GlitchBlock(
        x = cx + (Random.nextFloat() - 0.5f) * 100f,
        y = cy + (Random.nextFloat() - 0.5f) * 100f,
        vx = (Random.nextFloat() - 0.5f) * 8f,
        vy = (Random.nextFloat() - 0.5f) * 8f,
        size = 4f + Random.nextFloat() * 20f,
        life = 0.8f + Random.nextFloat() * 1.5f,
        maxLife = 2.3f,
        color = when (Random.nextInt(3)) {
            0 -> cfg.primary
            1 -> cfg.secondary
            else -> Color.White
        },
        shape = shapes[Random.nextInt(shapes.size)],
        rotation = Random.nextFloat() * (Math.PI * 2).toFloat(),
        rotSpeed = (Random.nextFloat() - 0.5f) * 0.4f
    )
}

// ============================================================
// 绘制
// ============================================================

private fun DrawScope.drawHexagon(
    cx: Float,
    cy: Float,
    radius: Float,
    color: Color,
    strokeWidth: Float
) {
    val path = Path()
    for (i in 0 until 6) {
        val angle = (i * Math.PI / 3).toFloat() - (Math.PI / 6).toFloat()
        val x = cx + cos(angle) * radius
        val y = cy + sin(angle) * radius
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color, style = Stroke(width = strokeWidth))
}

private fun DrawScope.drawGlitchShape(block: GlitchBlock, color: Color) {
    translate(block.x, block.y) {
        rotate(block.rotation * 180f / Math.PI.toFloat()) {
            val s = block.size
            when (block.shape) {
                GlitchShape.SQUARE -> drawRect(
                    color = color,
                    topLeft = Offset(-s / 2f, -s / 2f),
                    size = Size(s, s)
                )
                GlitchShape.CIRCLE -> drawCircle(color = color, radius = s / 2f)
                GlitchShape.TRIANGLE -> {
                    val path = Path().apply {
                        moveTo(0f, -s / 2f)
                        lineTo(s / 2f, s / 2f)
                        lineTo(-s / 2f, s / 2f)
                        close()
                    }
                    drawPath(path, color)
                }
                GlitchShape.DIAMOND -> {
                    val path = Path().apply {
                        moveTo(0f, -s / 2f)
                        lineTo(s / 2f, 0f)
                        lineTo(0f, s / 2f)
                        lineTo(-s / 2f, 0f)
                        close()
                    }
                    drawPath(path, color)
                }
            }
        }
    }
}