package mio.lock.kill.core.rescue

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout

/**
 * 救援触发用的高优先级浮层。
 *
 * 与普通悬浮窗的区别：
 *  - Android 8 以下用 TYPE_SYSTEM_ALERT(2010)，层级高于 TYPE_APPLICATION_OVERLAY
 *  - 不可触摸、不抢焦点，只作为触发载体，不会挡住用户正常操作
 *  - 检测到音量键连按即移除
 */
object RescueTriggerLayer {

    private const val TAG = "RescueOverlay"

    private var view: FrameLayout? = null
    private var wm: WindowManager? = null

    /** 挂载触发层 */
    fun attach(context: Context): Boolean = runCatching {
        if (view != null) return true

        val manager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wm = manager

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        }

        val params = WindowManager.LayoutParams(
            1,
            1,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val v = FrameLayout(context)
        manager.addView(v, params)
        view = v
        true
    }.getOrElse {
        false
    }

    fun detach() {
        val v = view ?: return
        runCatching { wm?.removeView(v) }
        view = null
        wm = null
    }
}
