package mio.lock.kill.core.safemode

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.TextView
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

class FakeSafeModeOverlay(
    private val context: Context,
    private val onCloseClicked: () -> Unit
) {

    private val TAG = "FakeSafeModeOverlay"
    private val wm: WindowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: TextView? = null
    private var animator: ValueAnimator? = null

    fun show() {
        if (view != null) return

        try {
            val tv = TextView(context).apply {
                text = "安全模式"
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(36, 18, 36, 18)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#CC000000"))
                    cornerRadius = 40f
                }
                isClickable = true
                isFocusable = false
                setOnClickListener {
                    AppLogger.i(TAG, "点击关闭")
                    onCloseClicked()
                }

                // 彩虹渐变
                val colors = intArrayOf(
                    0xFFFF0000.toInt(),
                    0xFFFF7F00.toInt(),
                    0xFFFFFF00.toInt(),
                    0xFF00FF00.toInt(),
                    0xFF00FFFF.toInt(),
                    0xFF0000FF.toInt(),
                    0xFF8B00FF.toInt(),
                    0xFFFF0000.toInt()
                )
                val lg = LinearGradient(
                    0f, 0f, 600f, 0f,
                    colors, null,
                    Shader.TileMode.REPEAT
                )
                paint.shader = lg
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                x = 40
                y = 80
            }

            wm.addView(tv, params)
            view = tv

            val matrix = Matrix()
            animator = ValueAnimator.ofFloat(0f, 600f).apply {
                duration = 2500
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    val v = it.animatedValue as Float
                    matrix.setTranslate(v, 0f)
                    tv.paint.shader?.setLocalMatrix(matrix)
                    tv.invalidate()
                }
                start()
            }

            AppLogger.i(TAG, "悬浮窗已显示")
        } catch (e: Exception) {
            AppLogger.e(TAG, "显示悬浮窗失败: ${e.message}")
        }
    }

    fun hide() {
        animator?.cancel()
        animator = null
        view?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
                AppLogger.w(TAG, "移除失败: ${e.message}")
            }
        }
        view = null
        AppLogger.i(TAG, "悬浮窗已隐藏")
    }
}