package mio.lock.kill.core.protect

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.drawable.Drawable

/**
 * 彩虹流动边缘。
 *
 * 用 SweepGradient 做一圈色相环，每帧给矩阵叠一个旋转，
 * 视觉上就是颜色沿圆周流动；不改 Paint 的 shader，避免每帧重建。
 *
 * strokeWidth 相对控件尺寸，保证不同球大小下边缘粗细一致。
 */
class RainbowRingDrawable(
    private val strokeRatio: Float = 0.09f,
    private val speedDegPerSec: Float = 90f,
    private val softness: Int = 0
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        alpha = 90
    }

    private var sweep: SweepGradient? = null
    private var glowShader: RadialGradient? = null
    private var lastW = 0
    private var lastH = 0

    private var angle = 0f
    private var lastTick = 0L

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width()
        val h = b.height()
        if (w <= 0 || h <= 0) return
        ensureShader(w, h)

        // 按真实时间推进，避免帧率差异导致快慢不一
        val now = System.nanoTime()
        if (lastTick != 0L) {
            val dt = (now - lastTick) / 1_000_000_000f
            angle = (angle + speedDegPerSec * dt) % 360f
        }
        lastTick = now

        sweep?.let {
            it.setLocalMatrix(android.graphics.Matrix().apply {
                setRotate(angle, w / 2f, h / 2f)
            })
            paint.shader = it
            glowPaint.shader = it
        }

        val inset = strokeRatio * w / 2f
        val cx = w / 2f
        val cy = h / 2f
        val radius = (minOf(w, h) / 2f) - inset

        glowPaint.strokeWidth = strokeRatio * w * 1.6f
        canvas.drawCircle(cx, cy, radius, glowPaint)

        paint.strokeWidth = strokeRatio * w
        canvas.drawCircle(cx, cy, radius, paint)
    }

    private fun ensureShader(w: Int, h: Int) {
        if (w == lastW && h == lastH && sweep != null) return
        lastW = w
        lastH = h
        val cx = w / 2f
        val cy = h / 2f
        sweep = SweepGradient(cx, cy, buildColors(), null)
    }

    /**
     * 按柔和度生成色环。
     *
     * softness=0   → 原色，饱和度高，视觉冲击强
     * softness=100 → 向白色混合 55%，同时略微降低不透明度，
     *                接近粉彩，适合在浅色桌面上不刺眼
     *
     * 用首尾同色保证色环无缝闭合，旋转时不会出现接缝。
     */
    private fun buildColors(): IntArray {
        val base = intArrayOf(
            0xFFFF0000.toInt(), 0xFFFF8A00.toInt(), 0xFFFFFF00.toInt(),
            0xFF00E676.toInt(), 0xFF00B0FF.toInt(), 0xFF7C4DFF.toInt(),
            0xFFFF00E0.toInt(), 0xFFFF0000.toInt()
        )
        if (softness <= 0) return base
        val k = softness / 100f * 0.55f
        return IntArray(base.size) { i ->
            val c = base[i]
            val a = (c ushr 24) and 0xFF
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val nr = (r + (255 - r) * k).toInt()
            val ng = (g + (255 - g) * k).toInt()
            val nb = (b + (255 - b) * k).toInt()
            (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
    }
    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
