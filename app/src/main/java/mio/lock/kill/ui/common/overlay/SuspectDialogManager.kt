package mio.lock.kill.ui.common.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

object SuspectDialogManager {

    private const val TAG = "SuspectDialog"
    private var currentView: ComposeView? = null
    private var overlayOwner: OverlayLifecycleOwner? = null
    private val handler = Handler(Looper.getMainLooper())

    /**
     * ★ 最小可用的 LifecycleOwner
     * applicationContext 不是 LifecycleOwner，必须自己造
     */
    private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
        private val lifecycleRegistry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = lifecycleRegistry

        private val store = ViewModelStore()
        override val viewModelStore: ViewModelStore get() = store

        private val savedStateController = SavedStateRegistryController.create(this)
        override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

        fun start() {
            savedStateController.performRestore(null)
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
            lifecycleRegistry.currentState = Lifecycle.State.STARTED
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
            store.clear()
        }
    }

    fun show(
        context: Context,
        packageName: String,
        appName: String,
        reason: String,
        autoConfirmSeconds: Int,
        onConfirm: () -> Unit,
        onIgnore: () -> Unit,
        onIgnoreAndWhitelist: () -> Unit
    ) {
        if (currentView != null) return   // 已有弹窗

        handler.post {
            try {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.BOTTOM
                }

                // ★ 自己造 LifecycleOwner
                val owner = OverlayLifecycleOwner().also {
                    it.start()
                    overlayOwner = it
                }

                val composeView = ComposeView(context).apply {
                    setViewTreeLifecycleOwner(owner)
                    setViewTreeViewModelStoreOwner(owner)
                    setViewTreeSavedStateRegistryOwner(owner)

                    setContent {
                        MaterialTheme {
                            SuspectDialogContent(
                                appName = appName,
                                packageName = packageName,
                                reason = reason,
                                autoConfirmSeconds = autoConfirmSeconds,
                                onConfirm = {
                                    AppLogger.w(TAG, "用户确认冻结+卸载: $packageName")
                                    dismiss(wm)
                                    onConfirm()
                                },
                                onIgnore = {
                                    AppLogger.i(TAG, "用户忽略本次: $packageName")
                                    dismiss(wm)
                                    onIgnore()
                                },
                                onIgnoreAndWhitelist = {
                                    AppLogger.i(TAG, "用户忽略并加白名单: $packageName")
                                    dismiss(wm)
                                    onIgnoreAndWhitelist()
                                },
                                onTimeout = {
                                    AppLogger.w(TAG, "超时自动处理: $packageName")
                                    dismiss(wm)
                                    onConfirm()
                                }
                            )
                        }
                    }
                }

                wm.addView(composeView, params)
                currentView = composeView

                AppLogger.i(TAG, "弹窗已显示: $packageName")

            } catch (e: Exception) {
                AppLogger.e(TAG, "弹窗失败: ${e.message}")
            }
        }
    }

    private fun dismiss(wm: WindowManager) {
        try {
            currentView?.let { wm.removeView(it) }
        } catch (e: Exception) {}
        currentView = null
        overlayOwner?.destroy()
        overlayOwner = null
    }

    @Composable
    private fun SuspectDialogContent(
        appName: String,
        packageName: String,
        reason: String,
        autoConfirmSeconds: Int,
        onConfirm: () -> Unit,
        onIgnore: () -> Unit,
        onIgnoreAndWhitelist: () -> Unit,
        onTimeout: () -> Unit
    ) {
        var remaining by remember { mutableIntStateOf(autoConfirmSeconds) }

        LaunchedEffect(Unit) {
            while (remaining > 0) {
                kotlinx.coroutines.delay(1000)
                remaining--
            }
            onTimeout()
        }

        val progress by animateFloatAsState(
            targetValue = remaining.toFloat() / autoConfirmSeconds.toFloat(),
            animationSpec = tween(1000, easing = LinearEasing),
            label = "countdown"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    // ===== 标题 =====
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.errorContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Warning,
                                null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "检测到可疑行为",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // ===== 应用信息 =====
                    Text(
                        appName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(16.dp))

                    // ===== 倒计时进度条 =====
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = MaterialTheme.colorScheme.error
                    )

                    Spacer(Modifier.height(6.dp))

                    Text(
                        "将在 $remaining 秒后自动冻结并卸载",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )

                    Spacer(Modifier.height(16.dp))

                    // ===== 主操作：冻结并卸载 =====
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text("冻结并卸载")
                    }

                    Spacer(Modifier.height(8.dp))

                    // ===== 次操作：本次忽略 / 忽略并加白名单 =====
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onIgnore,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("本次忽略", fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = onIgnoreAndWhitelist,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("忽略并加白名单", fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}