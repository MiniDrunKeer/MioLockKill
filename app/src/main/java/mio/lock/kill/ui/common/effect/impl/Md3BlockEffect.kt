package mio.lock.kill.ui.common.effect.impl
import mio.lock.kill.ui.common.toast.MioToasterHolder

import mio.lock.kill.ui.common.effect.BlockEffect
import mio.lock.kill.ui.common.effect.BlockEffectType
import mio.lock.kill.ui.common.effect.ColorSlot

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
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.delay
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class Md3BlockEffect : BlockEffect {

    override val id: String = "md3_fullscreen"
    override val displayName: String = "MD3 全屏"
    override val description: String = "Material You 动态取色 · 全屏 · 主题色粒子"

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var dismissRunnable: Runnable? = null
    private var lifecycleOwner: Md3LifecycleOwner? = null

    override fun show(context: Context, type: BlockEffectType, durationMs: Long) {
    AppLogger.d("Md3BlockEffect", "===== show() 被调用 type=$type duration=$durationMs =====")

    val prefs = context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)
    val enabled = prefs.getBoolean("show_block_effect", true)
    AppLogger.d("Md3BlockEffect", "show_block_effect=$enabled")
    if (!enabled) {
        AppLogger.w("Md3BlockEffect", "特效被用户关闭，跳过")
        return
    }

    val windowType = ensureWindowType(context) ?: run {
        AppLogger.w("Md3BlockEffect", "没有可用的 Window 类型，无法显示特效")
        MioToasterHolder.show("请先开启悬浮窗权限后才能预览特效")
        return
    }

    dismiss()

    // ★ 关键：TYPE_ACCESSIBILITY_OVERLAY 必须用无障碍服务的 WindowManager
    val a11yService = try {
        MyAccessibilityService.getInstance()
    } catch (_: Throwable) {
        null
    }

    windowManager = if (
        windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        && a11yService != null
    ) {
        AppLogger.d("Md3BlockEffect", "使用无障碍服务的 WindowManager")
        a11yService.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    } else {
        AppLogger.d("Md3BlockEffect", "使用传入 Context 的 WindowManager")
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    val owner = Md3LifecycleOwner().also {
        it.onCreate()
        it.onStart()
        lifecycleOwner = it
    }
    AppLogger.d("Md3BlockEffect", "LifecycleOwner 已创建并启动")

    val composeView = ComposeView(context).apply {
        setViewTreeLifecycleOwner(owner)
        setViewTreeSavedStateRegistryOwner(owner)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            val colorScheme = md3DynamicColorScheme()
            MaterialTheme(colorScheme = colorScheme) {
                var visible by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    AppLogger.d("Md3BlockEffect", "Compose LaunchedEffect -> visible=true")
                    visible = true
                }

                Md3FullScreenContent(
                    type = type,
                    visible = visible,
                    onClose = {
                        AppLogger.d("Md3BlockEffect", "onClose 触发（用户点击关闭）")
                        dismiss()
                    }
                )
            }
        }
    }
    AppLogger.d("Md3BlockEffect", "ComposeView 已创建，准备 addView")

    overlayView = composeView

    AppLogger.d("Md3BlockEffect", "windowType=$windowType, SDK=${Build.VERSION.SDK_INT}")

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
        windowManager?.addView(composeView, params)
        AppLogger.i("Md3BlockEffect", "★ addView 成功")

        val runnable = Runnable {
            AppLogger.d("Md3BlockEffect", "自动 dismiss 定时器触发（${durationMs}ms）")
            dismiss()
        }
        dismissRunnable = runnable
        Handler(Looper.getMainLooper()).postDelayed(runnable, durationMs)
    } catch (e: Exception) {
        AppLogger.e(
            "Md3BlockEffect",
            "★ addView 失败: ${e.javaClass.simpleName}: ${e.message}"
        )
        e.printStackTrace()
        dismiss()
    }
}

    override fun dismiss() {
        AppLogger.d("Md3BlockEffect", "dismiss() 被调用, overlayView=${overlayView != null}")

        dismissRunnable?.let {
            Handler(Looper.getMainLooper()).removeCallbacks(it)
            AppLogger.d("Md3BlockEffect", "已移除 dismiss 定时器")
        }
        dismissRunnable = null

        try {
            overlayView?.let {
                windowManager?.removeView(it)
                AppLogger.d("Md3BlockEffect", "removeView 成功")
            }
        } catch (e: Exception) {
            AppLogger.e("Md3BlockEffect", "removeView 失败: ${e.message}")
        }

        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        overlayView = null
        windowManager = null
    }

    // ============================================================
    // Window 类型决定 + Shizuku 自动授权
    // ============================================================

    /**
     * 返回可用的 Window 类型，无法使用时返回 null。
     * 优先级：
     *  1. 无障碍在跑 → TYPE_ACCESSIBILITY_OVERLAY
     *  2. 有 SYSTEM_ALERT_WINDOW 权限 → TYPE_APPLICATION_OVERLAY
     *  3. 没权限 → 尝试 Shizuku 授权 → 授权成功走 2，失败返回 null
     *  4. SDK < 26 → TYPE_SYSTEM_ALERT
     */
    private fun ensureWindowType(context: Context): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            AppLogger.d("Md3BlockEffect", "SDK<26, 使用 TYPE_SYSTEM_ALERT")
            return WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        }

        // 1. 无障碍在跑
        val a11yRunning = try {
            MyAccessibilityService.getInstance() != null
        } catch (_: Throwable) {
            false
        }
        if (a11yRunning) {
            AppLogger.d("Md3BlockEffect", "无障碍在跑 → TYPE_ACCESSIBILITY_OVERLAY")
            return WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        }

        // 2. 已有悬浮窗权限
        if (Settings.canDrawOverlays(context)) {
            AppLogger.d("Md3BlockEffect", "已有悬浮窗权限 → TYPE_APPLICATION_OVERLAY")
            return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        // 3. 尝试 Shizuku 自动授权
        AppLogger.i("Md3BlockEffect", "没有悬浮窗权限，尝试 Shizuku 自动授权")
        val granted = tryAutoGrantOverlayViaShizuku(context)
        if (granted && Settings.canDrawOverlays(context)) {
            AppLogger.i("Md3BlockEffect", "★ Shizuku 授权成功")
            return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        AppLogger.w("Md3BlockEffect", "Shizuku 授权失败或不可用")
        return null
    }

    /**
     * 用 Shizuku 执行 appops 命令，授予 SYSTEM_ALERT_WINDOW 权限。
     * 需要 Shizuku 已在运行且已授权本 App。
     */
    private fun tryAutoGrantOverlayViaShizuku(context: Context): Boolean {
    return try {
        if (!roro.stellar.Stellar.pingBinder()) {
            AppLogger.w("Md3BlockEffect", "Stellar 未运行")
            return false
        }

        if (!roro.stellar.Stellar.checkSelfPermission("stellar")) {
            AppLogger.w("Md3BlockEffect", "Stellar 未授权本 App")
            return false
        }

        val cmd = "appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow"
        val process = roro.stellar.Stellar.newProcess(
            arrayOf("sh", "-c", cmd), null, null
        ) ?: return false
        process.waitFor()

        Thread.sleep(300)
        Settings.canDrawOverlays(context)
    } catch (e: Exception) {
        AppLogger.e("Md3BlockEffect", "Stellar 授权异常: ${e.message}")
        false
    }
}
}

// ============================================================
// ComposeView 生命周期支持
// ============================================================
private class Md3LifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {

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

// ============================================================
// 动态取色
// ============================================================
@Composable
private fun md3DynamicColorScheme() = run {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (isDark) darkColorScheme() else lightColorScheme()
    }
}

// ============================================================
// 全屏内容
// ============================================================
@Composable
private fun Md3FullScreenContent(
    type: BlockEffectType,
    visible: Boolean,
    onClose: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val accent = when (type.slot) {
        ColorSlot.PRIMARY -> colorScheme.primary
        ColorSlot.TERTIARY -> colorScheme.tertiary
        ColorSlot.ERROR -> colorScheme.error
    }
    val accentContainer = when (type.slot) {
        ColorSlot.PRIMARY -> colorScheme.primaryContainer
        ColorSlot.TERTIARY -> colorScheme.tertiaryContainer
        ColorSlot.ERROR -> colorScheme.errorContainer
    }
    val onAccentContainer = when (type.slot) {
        ColorSlot.PRIMARY -> colorScheme.onPrimaryContainer
        ColorSlot.TERTIARY -> colorScheme.onTertiaryContainer
        ColorSlot.ERROR -> colorScheme.onErrorContainer
    }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(240, easing = LinearOutSlowInEasing),
        label = "scrim"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.6f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "iconScale"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(400, delayMillis = 120, easing = LinearOutSlowInEasing),
        label = "contentAlpha"
    )
    val contentOffset by animateFloatAsState(
        targetValue = if (visible) 0f else 24f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "contentOffset"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.surface.copy(alpha = 0.98f * scrimAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(360.dp)
                .alpha(0.06f * scrimAlpha)
                .clip(CircleShape)
                .background(accent)
        )
        Box(
            modifier = Modifier
                .size(240.dp)
                .alpha(0.08f * scrimAlpha)
                .clip(CircleShape)
                .background(accent)
        )

        Md3Particles(visible = visible, accent = accent)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .graphicsLayer {
                    translationY = contentOffset
                    this.alpha = contentAlpha
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .scale(iconScale)
                    .clip(RoundedCornerShape(32.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                accentContainer,
                                accentContainer.copy(alpha = 0.7f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = type.icon,
                    contentDescription = null,
                    tint = onAccentContainer,
                    modifier = Modifier.size(56.dp)
                )
            }

            Spacer(Modifier.height(32.dp))

            Text(
                text = type.title,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = type.subtitle,
                fontSize = 16.sp,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(48.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(colorScheme.surfaceContainerHighest)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onClose() }
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "点击任意位置关闭",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(24.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.8f))
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "关闭",
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

// ============================================================
// 主题色粒子
// ============================================================
@Composable
private fun Md3Particles(visible: Boolean, accent: Color) {
    if (!visible) return

    val palette = remember(accent) {
        listOf(
            accent.copy(alpha = 0.8f),
            accent.copy(alpha = 0.4f),
            accent.copy(alpha = 0.2f)
        )
    }

    val particles = remember {
        List(40) { index ->
            Md3ParticleSpec(
                angleDeg = index * 9f + Random.nextFloat() * 12f,
                colorIndex = index % 3,
                size = Random.nextInt(4, 12).dp,
                distance = Random.nextFloat() * 0.4f + 0.3f,
                durationMs = Random.nextInt(1600, 2600),
                delayMs = Random.nextInt(0, 500)
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val centerX = maxWidth / 2
        val centerY = maxHeight / 2
        val distancePx = with(density) { (maxWidth * 0.5f).toPx() }

        particles.forEach { p ->
            val progress = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                delay(p.delayMs.toLong())
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = p.durationMs,
                        easing = LinearOutSlowInEasing
                    )
                )
            }

            val angleRad = Math.toRadians(p.angleDeg.toDouble())
            val dx = cos(angleRad).toFloat() * distancePx * p.distance * progress.value
            val dy = sin(angleRad).toFloat() * distancePx * p.distance * progress.value

            val alpha = (1f - progress.value).coerceIn(0f, 1f)
            val scale = (1f - progress.value * 0.5f).coerceIn(0f, 1f)

            Box(
                modifier = Modifier
                    .offset(
                        x = centerX + with(density) { dx.toDp() } - p.size / 2,
                        y = centerY + with(density) { dy.toDp() } - p.size / 2
                    )
                    .size(p.size)
                    .scale(scale)
                    .alpha(alpha)
                    .background(color = palette[p.colorIndex], shape = CircleShape)
            )
        }
    }
}

private data class Md3ParticleSpec(
    val angleDeg: Float,
    val colorIndex: Int,
    val size: androidx.compose.ui.unit.Dp,
    val distance: Float,
    val durationMs: Int,
    val delayMs: Int
)
