package mio.lock.kill.ui.common.effect
import mio.lock.kill.ui.common.toast.MioToasterHolder

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * BlockEffect 抽象基类。
 *
 * 复用所有特效的公共逻辑：
 * - WindowType 决策（无障碍优先）
 * - WindowManager 获取
 * - LifecycleOwner（给 ComposeView 用）
 * - addView / removeView
 * - 自动 dismiss
 * - Shizuku 自动授权悬浮窗
 *
 * 子类只需实现 id / displayName / description + buildOverlayView()
 */
abstract class BaseBlockEffect : BlockEffect {

    protected val TAG: String get() = this::class.java.simpleName

    protected var windowManager: WindowManager? = null
    protected var overlayView: View? = null
    protected var dismissRunnable: Runnable? = null
    protected var lifecycleOwner: EffectLifecycleOwner? = null

    /**
     * 子类实现：构建显示用的 View。
     */
    protected abstract fun buildOverlayView(
        context: Context,
        type: BlockEffectType,
        durationMs: Long
    ): View

    /**
     * 子类可覆写：是否检查 show_block_effect 开关（默认 true）
     */
    protected open fun shouldCheckShowBlockEffect(): Boolean = true

    final override fun show(context: Context, type: BlockEffectType, durationMs: Long) {
        AppLogger.d(TAG, "show() type=$type duration=$durationMs")

        // 1. 检查开关
        if (shouldCheckShowBlockEffect()) {
            val prefs = context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("show_block_effect", true)) {
                AppLogger.w(TAG, "特效被关闭，跳过")
                return
            }
        }

        // 2. WindowType
        val windowType = ensureWindowType(context)
        if (windowType == null) {
            AppLogger.w(TAG, "无可用 WindowType，跳过")
            MioToasterHolder.show("请先开启悬浮窗权限后才能预览特效")
            return
        }

        // 3. 清理旧的
        dismiss()

        // 4. WindowManager
        val a11yService = try { MyAccessibilityService.getInstance() } catch (_: Throwable) { null }
        windowManager = if (
            windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            && a11yService != null
        ) {
            a11yService.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        } else {
            context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        }

        // 5. LifecycleOwner
        lifecycleOwner = EffectLifecycleOwner().also {
            it.onCreate()
            it.onStart()
        }

        // 6. 子类构建 View
        val view = try {
            buildOverlayView(context, type, durationMs)
        } catch (e: Exception) {
            AppLogger.e(TAG, "buildOverlayView 失败: ${e.message}")
            dismiss()
            return
        }
        overlayView = view

        // 7. addView
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        try {
            windowManager?.addView(view, params)
            AppLogger.i(TAG, "★ addView 成功")

            // 8. 自动 dismiss
            val runnable = Runnable { dismiss() }
            dismissRunnable = runnable
            Handler(Looper.getMainLooper()).postDelayed(runnable, durationMs)
        } catch (e: Exception) {
            AppLogger.e(TAG, "★ addView 失败: ${e.javaClass.simpleName}: ${e.message}")
            dismiss()
        }
    }

    override fun dismiss() {
        dismissRunnable?.let { Handler(Looper.getMainLooper()).removeCallbacks(it) }
        dismissRunnable = null

        try {
            overlayView?.let { windowManager?.removeView(it) }
        } catch (_: Exception) {}

        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        overlayView = null
        windowManager = null
    }

    // ============================================================
    // WindowType 决策
    // ============================================================

    protected open fun ensureWindowType(context: Context): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            return WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        }

        // 1. 无障碍在跑 → TYPE_ACCESSIBILITY_OVERLAY（无需悬浮窗权限）
        val a11y = try { MyAccessibilityService.getInstance() } catch (_: Throwable) { null }
        if (a11y != null) return WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY

        // 2. 有悬浮窗权限 → TYPE_APPLICATION_OVERLAY
        if (Settings.canDrawOverlays(context)) return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

        // 3. Shizuku 授权
        val granted = tryAutoGrantOverlayViaShizuku(context)
        if (granted && Settings.canDrawOverlays(context)) {
            return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        return null
    }

    protected open fun tryAutoGrantOverlayViaShizuku(context: Context): Boolean {
    return try {
        if (!roro.stellar.Stellar.pingBinder()) return false
        if (!roro.stellar.Stellar.checkSelfPermission("stellar")) return false

        val cmd = "appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow"
        val p = roro.stellar.Stellar.newProcess(
            arrayOf("sh", "-c", cmd), null, null
        ) ?: return false
        p.waitFor()
        Thread.sleep(300)
        Settings.canDrawOverlays(context)
    } catch (e: Exception) {
        AppLogger.e(TAG, "Stellar 授权异常: ${e.message}")
        false
    }
}

    /**
     * 子类在 buildOverlayView 里可获取 LifecycleOwner 绑定给 ComposeView。
     */
    protected fun currentLifecycleOwner(): EffectLifecycleOwner? = lifecycleOwner
}

/**
 * 通用 LifecycleOwner + SavedStateRegistryOwner（给 ComposeView 用）。
 */
class EffectLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    fun onCreate() {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    fun onStart() {
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
    }
}
