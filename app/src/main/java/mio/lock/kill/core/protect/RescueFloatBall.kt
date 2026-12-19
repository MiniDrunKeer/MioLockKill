package mio.lock.kill.core.protect

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import mio.lock.kill.R
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 手动救援悬浮球。
 *
 * 触发逻辑与音量键连按完全一致（都汇合到 RESCUE_TRIGGER 广播），
 * 但走的是无障碍浮层而不是 Activity —— 所以点击时不会整屏重排，
 * 不会出现"卡一下"。
 *
 * 外观可在「手动救援设置」里改：
 *   图标：本应用图标 / 相册自选图片 / 文字
 *   大小：40–96 dp
 *   旋转：缓慢自转
 *   吸附：松手是否贴到左右边缘
 */
object RescueFloatBall {

    private const val TAG = "FloatBall"

    /** 拖动超过这个距离就不算点击 */
    private const val TOUCH_SLOP_DP = 8

    private val main = Handler(Looper.getMainLooper())

    private var service: AccessibilityService? = null
    private var wm: WindowManager? = null
    private var root: FrameLayout? = null
    private var spin: Runnable? = null

    /** 当前悬浮球窗口的屏幕几何，供覆盖检测精确定位自己 */
    private var geoLeft = -1
    private var geoTop = -1
    private var geoSize = -1

    /** 用户主动关闭 / 弹窗遮挡时的抑制标记 */
    private var suppressed = false

    private var touchDownX = 0f
    private var touchDownY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false

    private fun dp(context: Context, v: Int): Int =
        (v * context.resources.displayMetrics.density).roundToInt()

    fun attach(s: AccessibilityService) {
        service = s
        if (RescueSettings.floatBallEnabled(s)) show(s)
    }

    fun detach() {
        remove()
        service = null
    }

    /** 弹窗打开：藏起来，避免挡住处置按钮 */
    fun hideForPanel() {
        suppressed = true
        remove()
    }

    /** 弹窗关闭：开关还开着就恢复 */
    fun restoreAfterPanel() {
        suppressed = false
        val s = service ?: return
        if (RescueSettings.floatBallEnabled(s)) show(s)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        RescueSettings.setFloatBallEnabled(context, enabled)
        if (enabled) {
            val s = service
            if (s != null) show(s) else AppLogger.w(TAG, "无障碍未连接，悬浮球等待中")
        } else {
            remove()
        }
    }

    /** 外观改动后重建，立即生效 */
    fun refresh() {
        val s = service ?: return
        if (!RescueSettings.floatBallEnabled(s)) return
        remove()
        if (!suppressed) show(s)
    }

    fun isShowing(): Boolean = root != null
    /**
     * 当前悬浮球窗口的屏幕几何：left, top, size。
     * 没显示时返回 -1，调用方需自行处理。
     */
    fun geometry(): IntArray = intArrayOf(geoLeft, geoTop, geoSize)

    private fun show(s: AccessibilityService) {
        if (root != null || suppressed) return

        main.post {
            runCatching {
                val w = s.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm = w

                val size = dp(s, RescueSettings.ballSize(s))
                val content = buildContentView(s)

                // 圆形裁剪容器：只有图标本身，没有底色也没有灰框
                val container = CircleContainer(s).apply {
                    addView(content, FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    ))
                }
                // 彩虹流动边缘（可选）
                if (RescueSettings.ballRainbow(s)) {
                    container.foreground = RainbowRingDrawable(
                        strokeRatio = RescueSettings.ballRingWidth(s) / 100f,
                        speedDegPerSec = RescueSettings.ballRainbowSpeed(s).toFloat(),
                        softness = RescueSettings.ballRingSoft(s)
                    )
                    container.startRainbow()
                }

                val params = WindowManager.LayoutParams(
                    size,
                    size,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    val dm = s.resources.displayMetrics
                    val defX = dm.widthPixels - size - dp(s, 8)
                    val defY = (dm.heightPixels * 0.62f).roundToInt()
                    x = RescueSettings.ballX(s).takeIf { it >= 0 } ?: defX
                    y = RescueSettings.ballY(s).takeIf { it >= 0 } ?: defY
                }

                container.setOnTouchListener { _, ev -> onTouch(s, w, container, params, ev) }

                w.addView(container, params)
                geoLeft = params.x; geoTop = params.y; geoSize = size
                root = container
                startSpin(container)
                AppLogger.i(TAG, "悬浮球已显示 size=" + size)
            }.onFailure {
                AppLogger.e(TAG, "悬浮球挂载失败: " + it.message)
                root = null
            }
        }
    }

    /** 按设置构造球内内容：应用图标 / 自定义图 / 文字 */
    private fun buildContentView(s: AccessibilityService): View {
        return when (RescueSettings.ballIconMode(s)) {
            RescueSettings.ICON_CUSTOM -> {
                val bmp = loadCustomIcon(s)
                if (bmp != null) {
                    ImageView(s).apply {
                        setImageBitmap(bmp)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                    }
                } else appIconView(s)
            }

            RescueSettings.ICON_TEXT -> TextView(s).apply {
                text = RescueSettings.ballText(s)
                setTextColor(Color.WHITE)
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#D32F2F"))
                }
            }

            else -> appIconView(s)
        }
    }

    /** 本应用自己的图标 */
    private fun appIconView(s: AccessibilityService): View {
        val iv = ImageView(s)
        val d: Drawable? = runCatching {
            s.packageManager.getApplicationIcon(s.packageName)
        }.getOrNull()
        if (d != null) {
            iv.setImageDrawable(d)
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
        } else {
            iv.setImageResource(R.drawable.icon)
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
        }
        return iv
    }

    /** 用户从相册选的图，按球大小缩放，避免 OOM */
    private fun loadCustomIcon(s: AccessibilityService): Bitmap? {
        val path = RescueSettings.ballIconPath(s) ?: return null
        val f = File(path)
        if (!f.exists()) return null
        return runCatching {
            val target = dp(s, RescueSettings.ballSize(s))
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            var scale = 1
            while (opts.outWidth / scale > target * 2) scale *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
                inSampleSize = scale
            })?.let { bmp ->
                Bitmap.createScaledBitmap(bmp, target, target, true).also {
                    if (it !== bmp) bmp.recycle()
                }
            }
        }.getOrNull()
    }

    /** 旋转：每帧转 0.4°，很慢但不占 CPU（只在可见时跑） */
    private fun startSpin(v: View) {
        if (!RescueSettings.ballRotate(v.context)) return
        stopSpin()
        val r = object : Runnable {
            private var deg = 0f
            override fun run() {
                if (root == null) return
                deg = (deg + 0.4f) % 360f
                v.rotation = deg
                main.postDelayed(this, 16)
            }
        }
        spin = r
        main.post(r)
    }

    private fun stopSpin() {
        spin?.let { main.removeCallbacks(it) }
        spin = null
    }

    private fun onTouch(
        s: AccessibilityService,
        w: WindowManager,
        v: View,
        params: WindowManager.LayoutParams,
        ev: MotionEvent
    ): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = ev.rawX
                touchDownY = ev.rawY
                startX = params.x
                startY = params.y
                dragging = false
                v.alpha = 0.75f
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - touchDownX
                val dy = ev.rawY - touchDownY
                if (!dragging && (abs(dx) > dp(s, TOUCH_SLOP_DP) || abs(dy) > dp(s, TOUCH_SLOP_DP))) {
                    dragging = true
                }
                if (dragging) {
                    val dm = s.resources.displayMetrics
                    params.x = (startX + dx).roundToInt()
                        .coerceIn(0, (dm.widthPixels - params.width).coerceAtLeast(0))
                    params.y = (startY + dy).roundToInt()
                        .coerceIn(0, (dm.heightPixels - params.height).coerceAtLeast(0))
                    runCatching { w.updateViewLayout(v, params) }
                    geoLeft = params.x; geoTop = params.y
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                v.alpha = 1f
                if (dragging) {
                    snapToEdge(s, w, v, params)
                } else if (ev.actionMasked == MotionEvent.ACTION_UP) {
                    AppLogger.i(TAG, "悬浮球点击，触发手动救援")
                    RescueTrigger.fireManual(s, fromBall = true)
                }
            }
        }
        return true
    }

    /** 松手后按设置吸附，并记下位置 */
    private fun snapToEdge(
        s: AccessibilityService,
        w: WindowManager,
        v: View,
        params: WindowManager.LayoutParams
    ) {
        val dm = s.resources.displayMetrics
        if (RescueSettings.ballSnapEdge(s)) {
            val gap = dp(s, 8)
            val mid = dm.widthPixels / 2
            params.x = if (params.x + params.width / 2 < mid) gap
            else dm.widthPixels - params.width - gap
        }
        params.x = params.x.coerceIn(0, (dm.widthPixels - params.width).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (dm.heightPixels - params.height).coerceAtLeast(0))
        runCatching { w.updateViewLayout(v, params) }
        RescueSettings.setBallPos(s, params.x, params.y)
        geoLeft = params.x; geoTop = params.y
    }

    private fun remove() {
        val v = root
        val w = wm
        root = null
        wm = null
        stopSpin()
        if (v != null && w != null) {
            main.post {
                runCatching { w.removeViewImmediate(v) }
                    .onFailure { runCatching { w.removeView(v) } }
            }
        }
    }
}

/**
 * 圆形裁剪容器。
 *
 * 图标统一裁成圆形，不带任何底色或灰色边框 ——
 * 之前用 FrameLayout + 圆角背景会被系统默认描边污染观感。
 *
 * 开了彩虹边缘时，内部按帧 invalidate，让 SweepGradient 持续旋转。
 */
private class CircleContainer(context: Context) : FrameLayout(context) {

    private val clipPath = android.graphics.Path()
    private var rainbow: Boolean = false

    private val ticker = object : Runnable {
        override fun run() {
            if (!rainbow) return
            invalidate()
            postDelayed(this, 16)
        }
    }

    fun startRainbow() {
        if (rainbow) return
        rainbow = true
        post(ticker)
    }

    override fun onDetachedFromWindow() {
        rainbow = false
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        if (rainbow) {
            val b = foreground
            if (b != null) b.setBounds(0, 0, width, height)
        }
        clipPath.reset()
        clipPath.addCircle(
            width / 2f, height / 2f,
            minOf(width, height) / 2f,
            android.graphics.Path.Direction.CW
        )
        val save = canvas.save()
        canvas.clipPath(clipPath)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)
    }
}
