package mio.lock.kill.ui.common.effect.impl

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.delay
import mio.lock.kill.ui.common.effect.BaseBlockEffect
import mio.lock.kill.ui.common.effect.BlockEffectType
import kotlin.random.Random

class MatrixBlockEffect : BaseBlockEffect() {

    override val id: String = "matrix"
    override val displayName: String = "黑客帝国"
    override val description: String = "绿色数字雨 · 母体代码流"

    private var matrixView: MatrixSurfaceView? = null

    override fun buildOverlayView(
        context: Context,
        type: BlockEffectType,
        durationMs: Long
    ): View {
        val owner = currentLifecycleOwner() ?: error("LifecycleOwner null")

        val root = FrameLayout(context).apply {
            setBackgroundColor(AndroidColor.BLACK)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
        }

        // 底层：SurfaceView 数字雨
        val matrix = MatrixSurfaceView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(matrix)
        matrixView = matrix

        // 顶层：ComposeView 文字 + 关闭
        val compose = ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setBackgroundColor(AndroidColor.TRANSPARENT)
            setContent {
                MatrixTextOverlay(
                    type = type,
                    onClose = { dismiss() }
                )
            }
        }
        root.addView(
            compose,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        return root
    }

    override fun dismiss() {
        matrixView?.stop()
        matrixView = null
        super.dismiss()
    }
}

// ============================================================
// SurfaceView：子线程画数字雨
// ============================================================

private class MatrixSurfaceView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {

    private var renderThread: Thread? = null
    @Volatile private var running = false
    private var screenW = 0
    private var screenH = 0

    private val paint = Paint().apply {
        isAntiAlias = false
        typeface = Typeface.MONOSPACE
        textSize = 22f
    }

    private val chars = "アカサタナハマヤラワイキシチニヒミリウクスツヌフムユルエケセテネヘメレオコソトノホモヨロヲ0123456789Z"

    private data class Column(
        val x: Float,
        var y: Float,
        val speed: Float,
        val length: Int,
        val chars: CharArray
    )

    private var columns: Array<Column> = emptyArray()
    private var lastTime = 0L
    private var tick = 0

    private val colorHead = AndroidColor.WHITE
    private val colorGreen = AndroidColor.rgb(0, 255, 65)
    private val colorGreen65 = AndroidColor.argb(165, 0, 255, 65)
    private val colorDim = AndroidColor.argb(140, 0, 143, 17)
    private val colorDark = AndroidColor.argb(128, 0, 59, 0)

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        running = true
        renderThread = Thread { renderLoop() }.also { it.start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        screenW = width
        screenH = height
        initColumns()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        running = false
        renderThread?.join(500)
        renderThread = null
    }

    fun stop() {
        running = false
        renderThread?.join(500)
        renderThread = null
    }

    private fun initColumns() {
        if (screenW <= 0 || screenH <= 0) return

        val charWidth = 22f
        val colCount = (screenW / charWidth).toInt() + 1
        columns = Array(colCount) { i ->
            val len = Random.nextInt(12, 28)
            val arr = CharArray(len) { chars.random() }
            Column(
                x = i * charWidth + Random.nextFloat() * 6f,
                y = -Random.nextFloat() * screenH * 2f,
                speed = 15f + Random.nextFloat() * 20f,
                length = len,
                chars = arr
            )
        }
    }

    private fun renderLoop() {
        while (running) {
            val now = System.currentTimeMillis()
            if (lastTime == 0L) lastTime = now
            val dt = ((now - lastTime) / 1000f).coerceAtMost(0.05f)
            lastTime = now
            tick++

            for (col in columns) {
                col.y += col.speed * dt * 60f
                if (tick % 2 == 0) {
                    repeat(2) {
                        val idx = Random.nextInt(col.chars.size)
                        col.chars[idx] = chars.random()
                    }
                }
                if (col.y > screenH + col.length * 22f) {
                    col.y = -col.length * 22f - Random.nextFloat() * 200f
                    for (j in col.chars.indices) {
                        col.chars[j] = chars.random()
                    }
                }
            }

            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) drawFrame(canvas)
            } catch (_: Exception) {
            } finally {
                if (canvas != null) {
                    try { holder.unlockCanvasAndPost(canvas) } catch (_: Exception) {}
                }
            }

            val elapsed = System.currentTimeMillis() - now
            val sleep = 16 - elapsed
            if (sleep > 0) {
                try { Thread.sleep(sleep) } catch (_: InterruptedException) { break }
            }
        }
    }

    private fun drawFrame(canvas: Canvas) {
        canvas.drawColor(AndroidColor.argb(90, 0, 0, 0))

        for (col in columns) {
            for (i in col.chars.indices) {
                val y = col.y + i * 22f
                if (y < -22f || y > screenH + 22f) continue

                val isHead = i == col.chars.size - 1
                val progress = i.toFloat() / col.chars.size

                paint.color = when {
                    isHead -> colorHead
                    progress > 0.75f -> colorGreen
                    progress > 0.4f -> colorGreen65
                    progress > 0.15f -> colorDim
                    else -> colorDark
                }
                paint.isFakeBoldText = isHead

                canvas.drawText(col.chars[i].toString(), col.x, y, paint)
            }
        }
    }
}

// ============================================================
// Compose 顶层文字
// ============================================================

@Composable
private fun MatrixTextOverlay(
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
            "disable" -> MatrixModeConfig(Color(0xFFFFB000), "已禁用", "ACCESS DENIED", "// SYSTEM PURGE")
            "full"    -> MatrixModeConfig(Color(0xFF00FF41), "已拦截", "SYSTEM INTERCEPTED", "// ALL TARGETS LOCKED")
            else      -> MatrixModeConfig(Color(0xFF00FF41), "已拦截", "SYSTEM INTERCEPTED", "// TARGET NEUTRALIZED")
        }
    }

    var flashAlpha by remember { mutableFloatStateOf(1f) }
    var mainShown by remember { mutableStateOf(false) }
    var subShown by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        androidx.compose.animation.core.Animatable(1f).animateTo(
            0f,
            tween(400, easing = LinearEasing)
        ) { flashAlpha = value }
        delay(400)
        mainShown = true
        delay(250)
        subShown = true
    }

    val mainScale by animateFloatAsState(
        targetValue = if (mainShown) 1f else 0.6f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "mainScale"
    )
    val mainAlpha by animateFloatAsState(
        targetValue = if (mainShown) 1f else 0f,
        animationSpec = tween(500, easing = LinearOutSlowInEasing),
        label = "mainAlpha"
    )
    val subAlpha by animateFloatAsState(
        targetValue = if (subShown) 1f else 0f,
        animationSpec = tween(400, easing = LinearEasing),
        label = "subAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "> MATRIX · ONLINE_",
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = cfg.primary,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .alpha(0.7f)
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = cfg.text,
                fontSize = 108.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                color = Color.White,
                modifier = Modifier
                    .scale(mainScale)
                    .alpha(mainAlpha),
                style = androidx.compose.ui.text.TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = cfg.primary,
                        offset = Offset.Zero,
                        blurRadius = 24f
                    )
                )
            )

            Spacer(Modifier.height(20.dp))

            Text(
                text = cfg.sub,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = cfg.primary,
                letterSpacing = 8.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(subAlpha)
            )
        }

        Text(
            text = cfg.hint,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = cfg.primary.copy(alpha = 0.6f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
        )

        if (flashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flashAlpha))
            )
        }

        Icon(
            Icons.Rounded.Close,
            contentDescription = "关闭",
            tint = cfg.primary.copy(alpha = 0.7f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(24.dp)
                .clip(CircleShape)
                .clickable(onClick = onClose)
        )
    }
}

private data class MatrixModeConfig(
    val primary: Color,
    val text: String,
    val sub: String,
    val hint: String
)