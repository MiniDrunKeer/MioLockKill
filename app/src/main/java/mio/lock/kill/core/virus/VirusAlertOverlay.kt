package mio.lock.kill.core.virus

import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.common.viewmodel.scan.ScanResult

/**
 * 病毒拦截悬浮窗。
 *
 * 以浮层形式覆盖在任意应用之上，不跳转 Activity：
 *  - 顶部等级 + 应用名
 *  - 命中特征、提供者 QQ、介绍
 *  - 三个操作：卸载、冻结、稍后处理
 *
 * 颜色取自 MaterialTheme，Android 12+ 跟随壁纸动态取色。
 */
object VirusAlertOverlay {

    private const val TAG = "VirusAlertOverlay"

    private var currentView: ComposeView? = null
    private var windowManager: WindowManager? = null
    private var owner: OverlayOwner? = null

    fun canDrawOverlays(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }

    fun requestPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + context.packageName)
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            }.onFailure { AppLogger.e(TAG, "请求悬浮窗权限失败: ${it.message}") }
        }
    }

    /**
     * 显示悬浮窗。
     *
     * @return true 表示已显示；false 表示无权限或失败
     */
    fun show(context: Context, result: ScanResult): Boolean {
        if (!canDrawOverlays(context)) {
            AppLogger.w(TAG, "无悬浮窗权限")
            return false
        }

        dismiss()

        return runCatching {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            windowManager = wm

            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            val o = OverlayOwner().also { it.start(); owner = it }

            lateinit var view: ComposeView
            view = ComposeView(context).apply {
                setViewTreeLifecycleOwner(o)
                setViewTreeViewModelStoreOwner(o)
                setViewTreeSavedStateRegistryOwner(o)
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setContent {
                    val ctx = LocalContext.current
                    val dark = isSystemInDarkTheme()
                    val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
                    } else {
                        if (dark) darkColorScheme() else lightColorScheme()
                    }
                    MaterialTheme(colorScheme = scheme) {
                        VirusOverlayCard(
                            result = result,
                            cardContext = ctx,
                            onFreeze = {
                                VirusActions.freeze(ctx, result.packageName)
                                dismiss()
                            },
                            onUninstall = {
                                VirusActions.openSystemUninstaller(ctx, result.packageName)
                                dismiss()
                            },
                            onDismiss = { dismiss() }
                        )
                    }
                }
            }

            wm.addView(view, params)
            currentView = view
            AppLogger.i(TAG, "悬浮窗已显示: ${result.packageName}")
            true
        }.getOrElse {
            AppLogger.e(TAG, "显示失败: " + it.message)
            currentView = null
            false
        }
    }

    fun dismiss() {
        val view = currentView ?: return
        runCatching { windowManager?.removeView(view) }
        currentView = null
        windowManager = null
        owner?.destroy()
        owner = null
    }

    /** 悬浮窗用的生命周期宿主 */
    private class OverlayOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
        private val reg = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = reg

        private val store = ViewModelStore()
        override val viewModelStore: ViewModelStore get() = store

        private val ctrl = SavedStateRegistryController.create(this)
        override val savedStateRegistry: SavedStateRegistry get() = ctrl.savedStateRegistry

        fun start() {
            ctrl.performRestore(null)
            reg.currentState = Lifecycle.State.CREATED
            reg.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            reg.currentState = Lifecycle.State.DESTROYED
            store.clear()
        }
    }
}

/**
 * 悬浮窗卡片。
 *
 * 尺寸受限，内容可滚动，保证小屏也能完整查看。
 */
/**
 * 悬浮窗卡片。
 *
 * 动效：
 *  - 整体从 92% 缩放弹入，配合淡入
 *  - 顶部图标带呼吸光晕
 *  - 列表项依次淡入
 */
@Composable
private fun VirusOverlayCard(
    result: ScanResult,
    onFreeze: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
    cardContext: android.content.Context? = null
) {
    val level = if (result.level > 0) {
        result.level
    } else if (result.isConfirmedVirus) {
        5
    } else {
        when {
            result.suspicionPercent >= 70 -> 4
            result.suspicionPercent >= 50 -> 3
            result.suspicionPercent >= 30 -> 2
            else -> 1
        }
    }

    val tone = when {
        level >= 4 -> MaterialTheme.colorScheme.error
        level >= 3 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val container = when {
        level >= 4 -> MaterialTheme.colorScheme.errorContainer
        level >= 3 -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }

    // 阶段：正常 / 删除中 / 成功 / 失败
    var phase by remember { mutableStateOf(CardPhase.NORMAL) }
    var failText by remember { mutableStateOf("") }

    // 进入动画
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enter.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    // 删除中：整体缩小淡出
    val exitScale by animateFloatAsState(
        targetValue = if (phase == CardPhase.DELETING) 0.82f else 1f,
        animationSpec = tween(340, easing = FastOutSlowInEasing),
        label = "exitScale"
    )
    val exitAlpha by animateFloatAsState(
        targetValue = if (phase == CardPhase.DELETING) 0f else 1f,
        animationSpec = tween(340, easing = FastOutSlowInEasing),
        label = "exitAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        when (phase) {
            CardPhase.SUCCESS -> SuccessPanel(onDone = onDismiss)

            CardPhase.FAILED -> FailedPanel(
                pkg = result.packageName,
                errorText = failText,
                onOpenSystem = onUninstall,
                onDismiss = onDismiss
            )

            else -> Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val v = enter.value
                        scaleX = (0.92f + 0.08f * v) * exitScale
                        scaleY = (0.92f + 0.08f * v) * exitScale
                        alpha = v * exitAlpha
                        translationY = (1f - v) * 40f
                    },
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 8.dp,
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val glow by rememberInfiniteTransition(label = "glow")
                            .animateFloat(
                                initialValue = 0.35f,
                                targetValue = 1f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(1400, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "glowAlpha"
                            )

                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .graphicsLayer { alpha = glow * 0.35f }
                                    .clip(CircleShape)
                                    .background(container)
                            )
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(container),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = tone
                                )
                            }
                        }

                        Spacer(Modifier.width(14.dp))

                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (level >= 4) "发现高风险应用" else "发现可疑应用",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = tone
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "风险等级 " + level + " / 5",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "关闭",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = result.appName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = result.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (result.matchedViruses.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            result.matchedViruses.forEachIndexed { index, virus ->
                                val itemIn = remember { Animatable(0f) }
                                LaunchedEffect(virus) {
                                    delay(90L * index)
                                    itemIn.animateTo(1f, tween(280))
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp)
                                        .graphicsLayer {
                                            alpha = itemIn.value
                                            translationY = (1f - itemIn.value) * 12f
                                        }
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        )
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = virus.virusName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tone
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = "提供者 QQ " +
                                                virus.authorQq.ifBlank { "未知" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (virus.description.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = virus.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // 强力卸载
                    Button(
                        onClick = {
                            phase = CardPhase.DELETING
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Icon(
                            Icons.Filled.Block,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("强力卸载", fontWeight = FontWeight.SemiBold)
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onUninstall,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("系统卸载")
                        }
                        OutlinedButton(
                            onClick = onFreeze,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("冻结")
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "稍后处理",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // 删除中触发实际卸载
    LaunchedEffect(phase) {
        if (phase != CardPhase.DELETING) return@LaunchedEffect

        val ctx = cardContext
        delay(360L) // 等位移动画播完

        val outcome = if (ctx != null) {
            VirusActions.uninstallChecked(ctx, result.packageName)
        } else {
            VirusActions.UninstallOutcome(
                VirusActions.UninstallStatus.FAILED,
                "缺少上下文，无法执行卸载"
            )
        }

        when (outcome.status) {
            VirusActions.UninstallStatus.SUCCESS -> {
                // 只切换阶段，自动关闭由 SuccessPanel 自己负责
                phase = CardPhase.SUCCESS
            }
            VirusActions.UninstallStatus.NEED_SYSTEM_UI,
            VirusActions.UninstallStatus.FAILED -> {
                failText = outcome.message.ifBlank { "卸载未完成，系统未返回原因" }
                if (ctx != null) {
                    VirusActions.openSystemUninstaller(ctx, result.packageName)
                }
                phase = CardPhase.FAILED
            }
        }
    }
}

/** 卡片阶段 */
private enum class CardPhase { NORMAL, DELETING, SUCCESS, FAILED }

/**
 * 卸载成功面板。
 *
 * 用 Lottie 播放打勾动画。没有动画资源时
 * 回退到 Compose 手绘的描边打勾。
 */
@Composable
private fun SuccessPanel(onDone: () -> Unit) {
    val scale = remember { Animatable(0.6f) }

    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        // 停留一段时间后自动关闭
        delay(1800L)
        onDone()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDone() },
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 36.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Lottie 打勾动画（光环 + 描边勾）
            LottieSuccessMark(
                modifier = Modifier.size(120.dp)
            )

            Spacer(Modifier.height(18.dp))

            Text(
                text = "已成功卸载",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "威胁已清除",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 卸载失败面板。
 *
 * 引导用户前往系统卸载器手动处理。
 */
@Composable
private fun FailedPanel(
    pkg: String,
    errorText: String,
    onOpenSystem: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.error
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "自动卸载失败",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(6.dp))
            // 真实失败原因
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(12.dp)
            ) {
                Text(
                    text = "错误信息",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(20.dp))

            Button(
                onClick = onOpenSystem,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("打开系统卸载器")
            }

            Spacer(Modifier.height(8.dp))

            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("关闭", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * 打勾动画。
 *
 * 优先播放 assets/lottie/success_check.json；
 * 资源缺失或渲染失败时，回退到 Compose 描边绘制。
 */
@Composable
private fun LottieSuccessMark(modifier: Modifier = Modifier) {
    var failed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (!failed) {
            val composition by rememberLottieComposition(
                LottieCompositionSpec.Asset("lottie/success_check.json")
            )
            val progress by animateLottieCompositionAsState(
                composition = composition,
                iterations = 1,
                isPlaying = true
            )

            if (composition == null) {
                FallbackCheckMark()
            } else {
                LottieAnimation(
                    composition = composition,
                    progress = { progress },
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            FallbackCheckMark()
        }
    }
}

/** 回退用描边打勾 */
@Composable
private fun FallbackCheckMark() {
    val checkProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        checkProgress.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
    }

    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier = Modifier.size(72.dp)) {
        val w = size.width
        val h = size.height
        val p = checkProgress.value

        val path = Path().apply {
            moveTo(w * 0.16f, h * 0.53f)
            lineTo(w * 0.40f, h * 0.76f)
            lineTo(w * 0.86f, h * 0.26f)
        }

        val measure = PathMeasure().apply { setPath(path, false) }
        val partial = Path()
        measure.getSegment(0f, measure.length * p, partial, true)

        drawPath(
            path = partial,
            color = color,
            style = Stroke(
                width = w * 0.12f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
