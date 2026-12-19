package mio.lock.kill.core.autodetect

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PlaylistAddCheck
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
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.core.protect.OverlaySuppressor
import mio.lock.kill.core.protect.SovereignSuppressor
import mio.lock.kill.core.protect.A11yGuard
import mio.lock.kill.core.protect.OverlayScanner
import mio.lock.kill.core.protect.OverlayTopology
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

object AutoProtectChoiceOverlay {

    private const val TAG = "AutoProtectChoiceOverlay"

    enum class Choice { DELETE, QUARANTINE, WHITELIST, IGNORE }

    private var currentView: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var wm: WindowManager? = null
    private val handler = Handler(Looper.getMainLooper())

    /** 轮询间隔：150ms。原来 800ms 太慢，抢不过对方的悬浮窗 */
    private const val WATCHDOG_INTERVAL_MS = 150L
    private var watchdog: Runnable? = null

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

    /**
     * 显示处置面板。
     *
     * @param threatenMode true 表示「前台已经没有别的应用了」——
     *        这时不是某个应用在作恶，而是我们刚把对方清掉、屏幕空了出来，
     *        面板文案改成「你是否受到威胁？」询问用户。
     *        false 则是常规的「这个应用可疑，怎么处理」。
     */
    fun show(
        context: Context,
        packageName: String,
        appName: String,
        reason: String,
        threatenMode: Boolean = false,
        onChoice: (Choice) -> Unit
    ) {
        if (currentView != null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            AppLogger.w(TAG, "无悬浮窗权限，放弃弹窗，默认忽略")
            onChoice(Choice.IGNORE)
            return
        }

        handler.post {
            try {
                val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm = windowManager

                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply { gravity = Gravity.BOTTOM }

                val o = OverlayOwner().also { it.start(); owner = it }

                val view = ComposeView(context).apply {
                    setViewTreeLifecycleOwner(o)
                    setViewTreeViewModelStoreOwner(o)
                    setViewTreeSavedStateRegistryOwner(o)
                    setContent {
                        MaterialTheme {
                            ChoiceContent(
                                appName = appName,
                                packageName = packageName,
                                reason = reason,
                                threatenMode = threatenMode,
                                onSelect = { choice ->
                                    AppLogger.i(TAG, "用户选择: $choice / $packageName")
                                    dismiss()
                                    onChoice(choice)
                                }
                            )
                        }
                    }
                }

                // 唯我独尊：先把对方打掉，再把自己的界面亮出来。
                //
                // 顺序（实测结论，不可颠倒）：
                //   1. 杀它同 UID 的守护脚本 —— 不断这一步，后面都会被它拉回来
                //   2. 撤它的无障碍           —— 断掉它「看得到屏幕」的能力
                //   3. 撤悬浮窗
                //   4. 强停
                //   5. 最后才 addView 显示我们的界面
                //
                // 如果先显示再打，它的保活脚本会在半秒内把无障碍挂回去、
                // 把窗口盖回来，用户看到的就是「提示正在覆盖屏幕」。
                if (packageName.isNotBlank() && SovereignSuppressor.isEnabled(context)) {
                    runCatching {
                        val r = SovereignSuppressor.strike(context, packageName)
                        AppLogger.w(
                            TAG,
                            "独尊打击 $packageName: 杀脚本=${r.scriptsKilled} " +
                                "无障碍=${r.a11yRemoved} 悬浮窗=${r.overlayRevoked} 强停=${r.forceStopped}"
                        )
                    }.onFailure {
                        AppLogger.e(TAG, "独尊打击失败: ${it.message}")
                    }
                }

                windowManager.addView(view, params)
                currentView = view
                AppLogger.i(TAG, "弹窗已显示: $packageName")

                startWatchdog(context)
            } catch (e: Exception) {
                AppLogger.e(TAG, "显示失败: ${e.message}")
            }
        }
    }

    /**
     * 弹窗存活监视。
     *
     * 只在「真的有人盖住我们的弹窗」时才动手：
     * 用窗口层级判断，而不是看前台包名——
     * 之前的实现只要前台不是自己就 force-stop，
     * 导致用户每 500ms 被切走一个应用，界面疯狂跳转。
     */
    /**
     * 面板存活监视。
     *
     * ## 为什么是 150ms
     *
     * 原来 800ms —— 太慢了。对方挂一个全屏悬浮窗到盖住我们，
     * 中间有近一秒的空窗期，用户已经看到错误界面了。
     *
     * latools 的做法是持续轮询 + dumpsys window 解析，
     * 我们照抄：每 150ms 扫一次，发现被盖立刻打掉。
     *
     * 节流在 OverlayScanner 内部（minIntervalMs=120），
     * 防止 dumpsys 太频繁把 CPU 打满。
     */
    private fun startWatchdog(context: Context) {
        val self = context.packageName
        val runnable = object : Runnable {
            override fun run() {
                try {
                    // ---- A. 用 dumpsys 扫全屏覆盖窗口 ----
                    val covers = OverlayScanner.coveringPackages(context, exclude = self)

                    for (pkg in covers) {
                        AppLogger.w(TAG, "检测到 $pkg 正在覆盖屏幕，开始抢占")

                        val sovereign = SovereignSuppressor.isEnabled(context) &&
                                SovereignSuppressor.requestPurge(context, pkg)

                        if (sovereign) {
                            AppLogger.w(TAG, "$pkg 已交给唯我独尊清场")
                        } else {
                            // 没开独尊也要打：走常规压制
                            Thread {
                                runCatching { OverlaySuppressor.suppress(context, pkg) }
                                    .onFailure { AppLogger.e(TAG, "压制失败: " + it.message) }
                            }.start()
                        }
                    }

                    // ---- B. 我们的无障碍被挤掉 → 立即反制 ----
                    if (!A11yGuard.selfEnabled(context)) {
                        AppLogger.w(TAG, "自身无障碍被摘，开始反制")
                        Thread {
                            runCatching { A11yGuard.fightBack(context) }
                                .onFailure { AppLogger.e(TAG, "反制失败: " + it.message) }
                        }.start()
                    }
                } catch (e: Exception) {
                    AppLogger.e(TAG, "watchdog 异常: ${e.message}")
                }
                if (currentView != null) handler.postDelayed(this, WATCHDOG_INTERVAL_MS)
            }
        }
        watchdog = runnable
        handler.postDelayed(runnable, WATCHDOG_INTERVAL_MS)
    }
    fun dismiss() {
        watchdog?.let { handler.removeCallbacks(it) }
        watchdog = null
        try {
            currentView?.let { wm?.removeView(it) }
        } catch (_: Exception) {}
        currentView = null
        wm = null
        owner?.destroy()
        owner = null
    }

    @Composable
    private fun ChoiceContent(
        appName: String,
        packageName: String,
        reason: String,
        threatenMode: Boolean,
        onSelect: (Choice) -> Unit
    ) {
        Box(Modifier.fillMaxWidth().padding(16.dp)) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(8.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.errorContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (threatenMode) Icons.Filled.Warning else Icons.Filled.Warning,
                                null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (threatenMode) "你是否受到威胁？" else "检测到风险",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                if (threatenMode) "屏幕已被清空，可能是它在作祟" else reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (threatenMode) "已拦截：$appName" else appName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (threatenMode) "如果它不是你装的，建议直接删除" else packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))

                    ChoiceButton("删除应用", Icons.Outlined.Delete,
                        MaterialTheme.colorScheme.error,
                        MaterialTheme.colorScheme.onError) { onSelect(Choice.DELETE) }
                    Spacer(Modifier.height(8.dp))
                    ChoiceButton("移入隔离区", Icons.Outlined.Inventory2,
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer) { onSelect(Choice.QUARANTINE) }
                    Spacer(Modifier.height(8.dp))
                    ChoiceButton("加入白名单", Icons.Outlined.PlaylistAddCheck,
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.onPrimaryContainer) { onSelect(Choice.WHITELIST) }
                    Spacer(Modifier.height(8.dp))
                    ChoiceButton("忽略本次", Icons.Outlined.Block,
                        MaterialTheme.colorScheme.surfaceContainerHighest,
                        MaterialTheme.colorScheme.onSurface) { onSelect(Choice.IGNORE) }
                }
            }
        }
    }

    @Composable
    private fun ChoiceButton(
        text: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        container: androidx.compose.ui.graphics.Color,
        content: androidx.compose.ui.graphics.Color,
        onClick: () -> Unit
    ) {
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content)
        ) {
            Icon(icon, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}
