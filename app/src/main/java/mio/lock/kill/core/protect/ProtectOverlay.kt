package mio.lock.kill.core.protect

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.ScrollView
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 拦截面板（无障碍浮层）。
 *
 * 配色跟随 Material3 主题（动态取色 / SeedBlue），
 * 圆角、间距、字重和 App 内页保持一致。
 *
 * 交互：
 *  - 三个按钮：强制删除 / 移入隔离区 / 稍后处理
 *  - 底部 5 秒倒计时，超时自动隔离
 *  - 倒计时期间未操作不算用户选择
 */
object ProtectOverlay {

    private const val TAG = "ProtectOverlay"
    private const val AUTO_DEFAULT_SEC = 15

    private val main = Handler(Looper.getMainLooper())
    private var service: AccessibilityService? = null

    private var root: View? = null
    private var wm: WindowManager? = null
    private var timer: Runnable? = null
    private var progress: ProgressBar? = null
    private var progressAnim: android.animation.ObjectAnimator? = null
    private var hint: TextView? = null

    private val busy = AtomicBoolean(false)

    fun attach(s: AccessibilityService) {
        service = s
        ProtectLog.log(s, "OVL", "attach: 无障碍服务已连接")
        AppLogger.i(TAG, "attach")
    }

    fun detach() {
        dismiss()
        service = null
    }

    fun isShowing(): Boolean = root != null

    // ============================================================
    // 主题色（手动解析 Material3 动态色，浮层拿不到 Compose 主题）
    // ============================================================

    internal class Palette(
        val surface: Int,
        val surfaceHigh: Int,
        val onSurface: Int,
        val onSurfaceVar: Int,
        val primary: Int,
        val onPrimary: Int,
        val primaryContainer: Int,
        val onPrimaryContainer: Int,
        val error: Int,
        val onError: Int,
        val errorContainer: Int,
        val onErrorContainer: Int,
        val outline: Int,
        val isDark: Boolean
    )

    /**
     * 主题色。
     *
     * 性能要点：绝不要在这里用 getIdentifier() 逐个查资源——
     * 那是运行时按字符串查资源表，单个几毫秒，十几个颜色叠加
     * 会让弹层第一次出现明显卡顿。
     *
     * 这里直接用 App 主题体系的固定色（SeedBlue），
     * 只在首次算一次并缓存，之后是纯内存读取。
     */
    @Volatile
    private var cachedPalette: Palette? = null
    @Volatile
    private var cachedDark: Boolean? = null

    internal fun palette(context: Context): Palette {
        val dark = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

        cachedPalette?.let { if (cachedDark == dark) return it }

        val p = if (dark) Palette(
            surface = 0xFF141218.toInt(),
            surfaceHigh = 0xFF211F26.toInt(),
            onSurface = 0xFFE6E0E9.toInt(),
            onSurfaceVar = 0xFFCAC4D0.toInt(),
            primary = 0xFFAAC7FF.toInt(),
            onPrimary = 0xFF002F65.toInt(),
            primaryContainer = 0xFF00458F.toInt(),
            onPrimaryContainer = 0xFFD6E3FF.toInt(),
            error = 0xFFF2B8B5.toInt(),
            onError = 0xFF601410.toInt(),
            errorContainer = 0xFF8C1D18.toInt(),
            onErrorContainer = 0xFFF9DEDC.toInt(),
            outline = 0xFF49454F.toInt(),
            isDark = true
        ) else Palette(
            surface = 0xFFFDFBFF.toInt(),
            surfaceHigh = 0xFFF3EDF7.toInt(),
            onSurface = 0xFF1A1B1F.toInt(),
            onSurfaceVar = 0xFF44474F.toInt(),
            primary = 0xFF1565C0.toInt(),
            onPrimary = 0xFFFFFFFF.toInt(),
            primaryContainer = 0xFFD6E3FF.toInt(),
            onPrimaryContainer = 0xFF001B3E.toInt(),
            error = 0xFFBA1A1A.toInt(),
            onError = 0xFFFFFFFF.toInt(),
            errorContainer = 0xFFFFDAD6.toInt(),
            onErrorContainer = 0xFF410002.toInt(),
            outline = 0xFF79747E.toInt(),
            isDark = false
        )
        cachedPalette = p
        cachedDark = dark
        return p
    }

    // ============================================================
    // 显示
    // ============================================================

    fun show(
        context: Context,
        pkg: String,
        appName: String,
        reason: String,
        source: String = "guard"
    ) {
        val s = service
        if (s == null) {
            ProtectLog.log(context, "OVL", "show: 无障碍服务未连接, service=null")
            return
        }
        if (!busy.compareAndSet(false, true)) {
            ProtectLog.log(context, "OVL", "show: busy=true，已有面板，忽略 $pkg")
            return
        }

        // 先拆旧面板；此时不要恢复悬浮球，因为新面板马上要挂上来
        suppressBallRestore = true
        dismissInternal()
        suppressBallRestore = false
        // 面板要出来了，把悬浮球收起来
        RescueFloatBall.hideForPanel()

        val w = s.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wm = w

        val view = build(s, pkg, appName, reason, source)

        // 参数照搬 pm 的做法：
        //   - TYPE_ACCESSIBILITY_OVERLAY(2032)：无障碍浮层，压在所有应用之上
        //   - FLAG_NOT_FOCUSABLE      吞掉不了焦点，不影响用户正在操作的应用
        //   - FLAG_NOT_TOUCH_MODAL    浮层外的触摸照常传给底下的应用
        //   - FLAG_LAYOUT_IN_SCREEN   可以铺到状态栏/导航栏区域
        //   - FLAG_SHOW_WHEN_LOCKED   锁屏上也能弹（pm 的 525064 里有这一位）
        //   - FLAG_HARDWARE_ACCELERATED 硬件加速，避免文字和圆角走软件绘制
        //
        // 全屏是为了让蒙层铺满；卡片本身仍是紧凑的，不会每帧刷整屏。
        //
        // 注意：这里【不能】加 FLAG_NOT_FOCUSABLE，也不能加 FLAG_ALT_FOCUSABLE_IM。
        // 前者让窗口永远拿不到输入焦点，后者会阻止输入法接管，
        // 两种都会让浮层里的 EditText 收不到软键盘（搜索框只能看不能打字）。
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            // 键盘弹出时压缩浮层，避免搜索框被挡住
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        // 真正挂载一次，返回是否成功（直接判定，不放局部函数，
        // 否则后面的私有方法会被 Kotlin 误判成局部函数）
        val attachOk = runCatching { w.addView(view, params); true }.getOrElse {
            ProtectLog.log(
                context, "OVL",
                "addView 失败: " + it.javaClass.simpleName + " " + it.message
            )
            AppLogger.e(TAG, "addView 失败: " + it.message)
            false
        }

        if (attachOk) {
            root = view
            protectLogOk(s, context, pkg, appName, reason)
        } else {
            // 挂不上 → 修无障碍 + 重新覆盖（最多 3 次），仍失败则处置抢占者
            OverlayBlockDetector.checkAndReclaim(
                context = context,
                retry = {
                    // 每次重试前重新取 WindowManager，
                    // 无障碍服务重连后旧 wm 会失效
                    val svc = mio.lock.kill.MyAccessibilityService.getInstance()
                    val fresh = svc?.getSystemService(android.content.Context.WINDOW_SERVICE)
                            as? android.view.WindowManager
                    if (fresh == null) {
                        false
                    } else {
                        runCatching { w.removeViewImmediate(view) }
                        val ok = runCatching { fresh.addView(view, params); true }
                            .getOrElse { false }
                        if (ok) {
                            wm = fresh
                            root = view
                        }
                        ok
                    }
                },
                onSuppressed = { blockedPkg ->
                    Thread {
                        val tip = OverlayBlockDetector.handleSuppressed(context, blockedPkg)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            runCatching {
                                android.widget.Toast.makeText(
                                    context.applicationContext, tip,
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }.start()
                }
            )

            if (root != null) {
                protectLogOk(s, context, pkg, appName, reason)
            } else {
                root = null; wm = null; busy.set(false)
            }
        }
    }

    /** 挂载成功后的统一收尾 */
    private fun protectLogOk(
        s: android.accessibilityservice.AccessibilityService,
        context: android.content.Context,
        pkg: String,
        appName: String,
        reason: String
    ) {
        ProtectLog.log(context, "OVL", "addView 成功 pkg=$pkg")
        AppLogger.i(TAG, "面板已显示: $pkg")
        startCountdown(s, pkg, appName, reason)
        Thread { runCatching { ProtectGuard.startPin() } }.start()
        startZOrderGuard()
    }

    private fun build(
        s: AccessibilityService,
        pkg: String,
        appName: String,
        reason: String,
        source: String
    ): View {
        val d = s.resources.displayMetrics.density
        val dpf: (Int) -> Int = { v -> (v * d).toInt() }
        val p = palette(s)

        // 外层容器：半透明蒙层
        val mask = FrameLayout(s).apply {
            // 半透明蒙层：压暗背景让面板聚焦，同时不需要阴影
            setBackgroundColor(if (p.isDark) 0x99000000.toInt() else 0x66000000.toInt())
            isClickable = true
        }

        // 卡片
        val card = LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpf(22), dpf(22), dpf(22), dpf(18))
            background = GradientDrawable().apply {
                setColor(p.surfaceHigh)
                cornerRadius = dpf(26).toFloat()
            }
            // 不用阴影：有蒙层就够分层了，阴影会让面板显得脏
        }

        // ---- 顶部：图标 + 标题 ----
        val head = LinearLayout(s).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val badge = TextView(s).apply {
            text = "!"
            setTextColor(p.onErrorContainer)
            textSize = 20f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(p.errorContainer)
                shape = GradientDrawable.OVAL
            }
            layoutParams = LinearLayout.LayoutParams(dpf(40), dpf(40))
        }
        head.addView(badge)

        val titleBox = LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpf(14), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleBox.addView(TextView(s).apply {
            text = if (source == "rescue") "手动介入" else "检测到可疑应用"
            setTextColor(p.error)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            includeFontPadding = false
        })
        titleBox.addView(TextView(s).apply {
            text = if (source == "rescue") "已获取前台应用，请选择处置方式" else "已强制停止，请选择处置方式"
            setTextColor(p.onSurfaceVar)
            textSize = 12.5f
            includeFontPadding = false
            setPadding(0, dpf(4), 0, 0)
        })
        head.addView(titleBox)
        card.addView(head)

        // ---- 应用信息 ----
        val info = LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpf(16), dpf(14), dpf(16), dpf(14))
            background = GradientDrawable().apply {
                setColor(p.primaryContainer)
                cornerRadius = dpf(18).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpf(16) }
        }
        info.addView(TextView(s).apply {
            text = appName.ifBlank { pkg }
            setTextColor(p.onPrimaryContainer)
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            includeFontPadding = false
        })
        info.addView(TextView(s).apply {
            text = pkg
            setTextColor(p.onPrimaryContainer)
            textSize = 11.5f
            alpha = 0.72f
            includeFontPadding = false
            setPadding(0, dpf(3), 0, 0)
        })
        if (reason.isNotBlank()) {
            info.addView(TextView(s).apply {
                text = reason
                setTextColor(p.onPrimaryContainer)
                textSize = 12f
                alpha = 0.85f
                includeFontPadding = false
                setPadding(0, dpf(8), 0, 0)
            })
        }
        card.addView(info)

        // ---- 倒计时提示 ----
        hint = TextView(s).apply {
            text = RescueSettings.autoActionSeconds(s).toString() + " 秒后自动移入隔离区"
            setTextColor(p.primary)
            textSize = 12.5f
            includeFontPadding = false
            setPadding(0, dpf(14), 0, dpf(6))
        }
        card.addView(hint)

        progress = ProgressBar(s, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = (RescueSettings.autoActionSeconds(s) * 10)
            progress = max
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpf(3)
            )
            runCatching { progressTintList = android.content.res.ColorStateList.valueOf(p.primary) }
        }
        card.addView(progress)

        // ---- 按钮 ----
        card.addView(actionButton(s, "强制删除", p.onError, p.error, dpf) {
            stopCountdown()
            runAction(s, pkg, appName, reason, SuspectActions.Kind.UNINSTALL)
        })

        card.addView(secondaryButton(s, "移入隔离区", p, dpf) {
            stopCountdown()
            runAction(s, pkg, appName, reason, SuspectActions.Kind.QUARANTINE)
        })

        // ---- 底部两个次要动作并排 ----
        val bottomRow = LinearLayout(s).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpf(8) }
        }

        bottomRow.addView(textButton(s, "选择应用", p.primary, dpf) {
            stopCountdown()
            openPicker(s, p, pkg, appName, reason)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dpf(42), 1f)
        })

        bottomRow.addView(textButton(s, "稍后处理", p.onSurfaceVar, dpf) {
            stopCountdown()
            dismiss()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dpf(42), 1f)
        })

        card.addView(bottomRow)

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.CENTER
            leftMargin = dpf(22)
            rightMargin = dpf(22)
        }
        mask.addView(card, lp)
        return mask
    }

    // ---- 主按钮 ----
    private fun actionButton(
        s: AccessibilityService,
        label: String,
        textColor: Int,
        bgColor: Int,
        dpf: (Int) -> Int,
        onClick: () -> Unit
    ): TextView {
        return TextView(s).apply {
            text = label
            setTextColor(textColor)
            textSize = 15.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            includeFontPadding = false
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = dpf(24).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpf(50)
            ).apply { topMargin = dpf(14) }
            isClickable = true
            setOnClickListener { onClick() }
        }
    }

    // ---- 次要按钮 ----
    private fun secondaryButton(
        s: AccessibilityService,
        label: String,
        p: Palette,
        dpf: (Int) -> Int,
        onClick: () -> Unit
    ): TextView {
        return TextView(s).apply {
            text = label
            setTextColor(p.primary)
            textSize = 15f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            includeFontPadding = false
            background = GradientDrawable().apply {
                setColor(0x00000000)
                setStroke(dpf(1), p.outline)
                cornerRadius = dpf(24).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpf(48)
            ).apply { topMargin = dpf(10) }
            isClickable = true
            setOnClickListener { onClick() }
        }
    }

    // ---- 文字按钮 ----
    private fun textButton(
        s: AccessibilityService,
        label: String,
        color: Int,
        dpf: (Int) -> Int,
        onClick: () -> Unit
    ): TextView {
        return TextView(s).apply {
            text = label
            setTextColor(color)
            textSize = 13.5f
            gravity = Gravity.CENTER
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpf(44)
            ).apply { topMargin = dpf(6) }
            isClickable = true
            setOnClickListener { onClick() }
        }
    }
    // ============================================================
    // 选择应用视图
    // ============================================================

    /**
     * 把当前面板内容换成应用列表。
     *
     * 不新建窗口，直接替换容器里的子 View：
     * 这样压制标志、窗口层级、动画都不受影响。
     */
    /**
     * 当前前台包名。
     *
     * 从无障碍的窗口列表里取"活动窗口"所属应用。
     * 取不到就返回 null，列表仍可用。
     */
    private fun currentForeground(s: AccessibilityService): String? = runCatching {
        s.windows
            .firstOrNull { it.isActive }
            ?.root?.packageName?.toString()
            ?: s.rootInActiveWindow?.packageName?.toString()
    }.getOrNull()

    /**
     * 从应用列表返回主面板。
     *
     * 不关闭浮层，只把容器里的内容换回主卡片。
     * build() 返回的是带蒙层的 FrameLayout，
     * 这里取它的子 View（真正的卡片）再放进容器，
     * 避免蒙层套蒙层。
     */
    private fun backToMain(
        s: AccessibilityService,
        p: ProtectOverlay.Palette,
        pkg: String,
        appName: String,
        reason: String
    ) {
        val container = root as? FrameLayout ?: return
        val d = s.resources.displayMetrics.density
        val dpf: (Int) -> Int = { v -> (v * d).toInt() }

        container.removeAllViews()

        // 重新构建主卡片，取出其中的卡片视图
        val rebuilt = build(s, pkg, appName, reason, "guard")
        val cardView: View = if (rebuilt is FrameLayout && rebuilt.childCount > 0) {
            val child = rebuilt.getChildAt(0)
            (rebuilt as? android.view.ViewGroup)?.removeView(child)
            child
        } else {
            rebuilt
        }

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.CENTER
            leftMargin = dpf(22)
            rightMargin = dpf(22)
        }
        container.addView(cardView, lp)

        // 重新开始倒计时
        startCountdown(s, pkg, appName, reason)
        ProtectLog.log(s, "OVL", "从列表返回主面板")
    }

    private fun openPicker(
        s: AccessibilityService,
        p: ProtectOverlay.Palette,
        pkg: String,
        appName: String,
        reason: String
    ) {
        val container = root as? FrameLayout ?: return
        val d = s.resources.displayMetrics.density
        val dpf: (Int) -> Int = { v -> (v * d).toInt() }

        container.removeAllViews()

        val picker = AppPickerView.build(
            s = s,
            foregroundPkg = currentForeground(s),
            p = p,
            onPick = { entry, kind ->
                AppLogger.i(TAG, "picker -> $kind ${entry.pkg}")
                Thread {
                    val r = when (kind) {
                        SuspectActions.Kind.UNINSTALL -> SuspectActions.uninstall(s, entry.pkg)
                        SuspectActions.Kind.QUARANTINE ->
                            SuspectActions.quarantine(s, entry.pkg, entry.label, "手动选择")
                        SuspectActions.Kind.RELEASE -> SuspectActions.release(s, entry.pkg)
                    }
                    AppLogger.i(TAG, "picker result ok=${r.ok} ${r.message}")
                    main.post {
                        toast(s, if (r.ok) "${entry.label} 已处理"
                        else r.message.take(60).ifBlank { "操作失败" })
                    }
                }.start()
            },
            onToggleWhitelist = { entry ->
                Thread {
                    val now = mio.lock.kill.core.guard.WhitelistStore.load(s)
                    val added = if (now.contains(entry.pkg)) {
                        mio.lock.kill.core.guard.WhitelistStore.remove(s, entry.pkg)
                    } else {
                        mio.lock.kill.core.guard.WhitelistStore.add(s, entry.pkg)
                    }
                    AppLogger.i(TAG, "whitelist toggle ${entry.pkg} -> $added")
                    main.post {
                        toast(s, if (added) "已加入忽略" else "已取消忽略")
                        // 重新载入列表，让标记即时刷新
                        openPicker(s, p, pkg, appName, reason)
                    }
                }.start()
            },
            // 返回：回到主面板，不是关闭浮层
            onClose = { backToMain(s, p, pkg, appName, reason) }
        )

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.CENTER
            leftMargin = dpf(16)
            rightMargin = dpf(16)
        }
        container.addView(picker, lp)

        // 列表页不自动处置，避免用户挑应用时被倒计时打断
        stopCountdown()
        hint?.text = ""
    }


    // ============================================================
    // 倒计时
    // ============================================================

    /**
     * 倒计时。
     *
     * 性能要点：不要用 100ms 高频 tick 去刷进度条——
     * 15 秒就是 150 次主线程 setProgress + setText，
     * 会和内容的 layout 抢时间，表现为面板发卡。
     *
     * 改成 1 秒一次，进度条自己做平滑动画（见 build 里的 ObjectAnimator）。
     */
    private fun startCountdown(
        s: AccessibilityService,
        pkg: String,
        appName: String,
        reason: String
    ) {
        stopCountdown()
        val total = RescueSettings.autoActionSeconds(s)
        var left = total

        // 进度条整体按剩余时间平滑推进，不再逐帧 setProgress
        progress?.apply {
            max = total
            progress = total
            val anim = android.animation.ObjectAnimator.ofInt(this, "progress", total, 0)
            anim.duration = total * 1000L
            anim.interpolator = android.view.animation.LinearInterpolator()
            anim.start()
            progressAnim = anim
        }

        val tick = object : Runnable {
            override fun run() {
                left -= 1
                if (left <= 0) {
                    timer = null
                    AppLogger.i(TAG, "倒计时结束，自动隔离 $pkg")
                    dismiss()
                    runActionAsync(
                        s, pkg, appName, reason.ifBlank { "超时未选择" },
                        SuspectActions.Kind.QUARANTINE
                    )
                    return
                }
                hint?.text = "$left 秒后自动移入隔离区"
                main.postDelayed(this, 1000L)
            }
        }
        timer = tick
        main.postDelayed(tick, 1000L)
    }

    /**
     * 面板显示期间持续把自己抢回最前。
     *
     * 对方应用会反复把自己的悬浮窗抬到最上层，
     * 单次 addView 只保证"当时在最上面"，之后会被压下去。
     *
     * 这里每 400ms 调一次 updateViewLayout 重新提交参数，
     * 触发窗口层级重排，把自己推回顶层。
     * 不用 remove/add，因为那样会闪。
     */
    private var zOrderJob: Runnable? = null
    private var zOrderParams: WindowManager.LayoutParams? = null

    /** 为 true 时 dismissInternal 不要恢复悬浮球（防止拆旧建新时球闪一下）*/
    @Volatile private var suppressBallRestore = false

    /** 被覆盖检测节拍：关键窗口期 100ms，之后 300ms */
    private const val TICK_FAST = 100L
    private const val TICK_SLOW = 300L

    /**
     * 覆盖守护（自适应节拍）。
     *
     * 原来的做法每 400ms 无条件 updateViewLayout 一次 ——
     * 那是持续触发窗口重排，CPU 不降频，是耗电和卡顿的主要来源，
     * 而且根本没判断「是不是真被盖了」。
     *
     * 现在的策略：
     *   1) 用 OverlayTopology.quickCheck 做纯本地判断
     *      （只看 bounds/type，不跨进程 getRoot）
     *   2) 没被覆盖时【什么都不做】，不提交布局
     *   3) 确认被覆盖才：认人 → 拉黑 → 关闭对方无障碍 → 收回自己的层级
     *
     * 节拍：
     *   面板刚弹出的前 3 秒用 100ms（用户能感知的最关键窗口期），
     *   之后退到 300ms 稳定观察。真正的「0.1s」只用在最需要的时候，
     *   长期挂着也不会持续吃电。
     */
    /**
     * 覆盖守护（自适应节拍）。
     *
     * 旧版每 400ms 无条件 updateViewLayout —— 持续触发重排，
     * 既不判断是否真被覆盖，也是耗电和卡顿的来源。
     *
     * 新版：
     *   1) 轻量检测（只看 bounds/type，不跨进程 getRoot）
     *   2) 没被覆盖时什么都不做，不提交布局
     *   3) 确认被覆盖才认人并处置
     *
     * 节拍：弹出后前 3 秒 100ms，之后 300ms；面板关闭即停止。
     */
    private fun startZOrderGuard() {
        zOrderJob?.let { main.removeCallbacks(it) }
        zOrderJob = null

        val startedAt = System.currentTimeMillis()
        val job = object : Runnable {
            override fun run() {
                if (wm == null || root == null) return
                val elapsed = System.currentTimeMillis() - startedAt
                runCatching { checkCoveredAndReclaim() }
                main.postDelayed(this, if (elapsed < 3000L) TICK_FAST else TICK_SLOW)
            }
        }
        zOrderJob = job
        main.postDelayed(job, TICK_FAST)
    }

    /**
     * 检查一次并处置。任何一步不确定都直接放弃，绝不误伤。
     */
    private fun checkCoveredAndReclaim() {
        val s = service ?: return
        val w = wm ?: return
        val v = root ?: return
        val dm = s.resources.displayMetrics
        val sw = dm.widthPixels
        val sh = dm.heightPixels

        val r = OverlayTopology.quickCheck(s, 0, 0, sw, sh)
        if (!r.covered) return

        // 认不出来就不动：宁可短暂被盖，也不能误杀
        val coverer = OverlayTopology.findCoverer(s, 0, 0, sw, sh) ?: return

        // 自己绝不处置自己
        if (coverer == s.packageName || coverer.startsWith(s.packageName + ".")) return

        // 系统界面不杀
        if (OverlayTopology.isDesktopOrSystem(s, coverer)) return

        ProtectLog.log(s, "OVL", "面板被 " + coverer + " 覆盖，开始回收")
        runCatching { OverlaySuppressor.suppress(s, coverer) }
        runCatching { w.updateViewLayout(v, zOrderParams ?: v.layoutParams) }
    }

    private fun stopZOrderGuard() {
        zOrderJob?.let { main.removeCallbacks(it) }
        zOrderJob = null
    }

    private fun stopCountdown() {
        timer?.let { main.removeCallbacks(it) }
        timer = null
        runCatching { progressAnim?.cancel() }
        progressAnim = null
    }

    // ============================================================
    // 动作
    // ============================================================

    private fun runAction(
        s: AccessibilityService,
        pkg: String,
        appName: String,
        reason: String,
        kind: SuspectActions.Kind
    ) {
        dismiss()
        runActionAsync(s, pkg, appName, reason, kind)
    }

    private fun runActionAsync(
        s: AccessibilityService,
        pkg: String,
        appName: String,
        reason: String,
        kind: SuspectActions.Kind
    ) {
        Thread {
            val r = when (kind) {
                SuspectActions.Kind.UNINSTALL -> SuspectActions.uninstall(s, pkg)
                SuspectActions.Kind.QUARANTINE -> SuspectActions.quarantine(s, pkg, appName, reason)
                SuspectActions.Kind.RELEASE -> SuspectActions.release(s, pkg)
            }
            AppLogger.i(TAG, "$kind -> ok=${r.ok} ${r.message}")
            main.post { toast(s, buildMessage(kind, r)) }
        }.start()
    }

    private fun buildMessage(kind: SuspectActions.Kind, r: SuspectActions.Result): String {
        return when {
            r.ok -> when (kind) {
                SuspectActions.Kind.UNINSTALL -> "已删除"
                SuspectActions.Kind.QUARANTINE -> "已移入隔离区"
                SuspectActions.Kind.RELEASE -> "已解除隔离"
            }
            else -> r.message.take(80).ifBlank { "操作失败" }
        }
    }

    private fun toast(s: AccessibilityService, msg: String) {
        runCatching {
            android.widget.Toast.makeText(s, msg, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    // ============================================================

    fun dismiss() {
        main.post { dismissInternal() }
    }

    private fun dismissInternal() {
        // 面板关闭，退出高压制，回到 5 秒兜底
        Thread { runCatching { ProtectGuard.stopPin() } }.start()
        stopCountdown()
        stopZOrderGuard()
        val v = root
        val w = wm
        root = null; wm = null; progress = null; hint = null
        busy.set(false)
        if (v != null && w != null) {
            runCatching { w.removeViewImmediate(v) }
                .onFailure { runCatching { w.removeView(v) } }
        }
        // 面板关掉，把悬浮球放回来（开关开着的话）
        if (!suppressBallRestore) RescueFloatBall.restoreAfterPanel()
    }


    /**
     * 没有可处置目标时的轻提示。
     *
     * 用同一个无障碍浮层，不跳转界面，2 秒后自动消失。
     */
    /**
     * 「你是否遇到危险？」面板 —— 手动触发但前台没有应用时显示。
     *
     * 场景：
     *   用户连按音量键想求助，但对方已经把前台应用杀掉、
     *   或者锁机层是独立的（桌面上什么都没有），
     *   这时候没法判断"哪个应用在作恶"。
     *
     * 所以只给两个选项：
     *   选择应用  → 让用户自己从列表里点出可疑的那个
     *   忽略      → 关闭面板
     *
     * 不提供强制删除 / 隔离 —— 因为此刻没有明确目标，
     * 盲目处置风险太大。
     */
    fun showDanger(context: Context) {
        val s = service ?: run {
            ProtectLog.log(context, "OVL", "showDanger: 无障碍未连接")
            return
        }
        if (!busy.compareAndSet(false, true)) {
            ProtectLog.log(context, "OVL", "showDanger: 已有面板")
            return
        }

        // 「你是否遇到危险？」同样要把球收起来
        RescueFloatBall.hideForPanel()
        val w = s.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wm = w

        val view = buildDanger(s)

        // flags 必须和 show() 一致：
        //   没有 FLAG_NOT_TOUCH_MODAL → 模态窗口不派发触摸给子 View → 点不动
        //
        // 注意这里【不调 dismissInternal()】。
        // 之前调了，它会把 busy 置回 false、起线程跑 stopPin、
        // 还要 removeViewImmediate 一遍 —— 刚建就拆，等于白做两次窗口增删，
        // 系统要重排整个 display，桌面就卡那一下。
        // 当前没有旧窗口时直接挂载即可；有旧窗口也只做一次原地替换。
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }

        runCatching {
            // 复用已有容器：只换内容，不动 window
            val old = root as? FrameLayout
            if (old != null) {
                old.removeAllViews()
                old.addView(view, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ))
                ProtectLog.log(context, "OVL", "showDanger 复用窗口")
            } else {
                w.addView(view, params)
                root = view
                ProtectLog.log(context, "OVL", "showDanger 已显示")
            }
            wm = w
            zOrderParams = params
            // ★ 危险面板同样启动覆盖守护（之前只有 show() 路径启动）
            startZOrderGuard()
        }.onFailure {
            ProtectLog.log(context, "OVL", "showDanger 失败: " + it.message)
            busy.set(false)
        }
    }

    /** 构建「你是否遇到危险？」面板 */
    private fun buildDanger(s: AccessibilityService): View {
        val d = s.resources.displayMetrics.density
        val dpf: (Int) -> Int = { v -> (v * d).toInt() }
        val p = palette(s)

        val mask = FrameLayout(s).apply {
            setBackgroundColor(if (p.isDark) 0x99000000.toInt() else 0x66000000.toInt())
            isClickable = true
            // 点蒙层空白处关闭面板，避免卡住关不掉
            setOnClickListener { dismiss() }
        }

        val card = LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpf(22), dpf(22), dpf(22), dpf(18))
            background = GradientDrawable().apply {
                setColor(p.surfaceHigh)
                cornerRadius = dpf(26).toFloat()
            }
            // 卡片自己吃掉点击，别传给蒙层
            isClickable = true
            setOnClickListener { }
        }

        // ---- 图标 + 标题 ----
        val head = LinearLayout(s).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val badge = TextView(s).apply {
            text = "!"
            setTextColor(p.onErrorContainer)
            textSize = 20f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(p.errorContainer)
                shape = GradientDrawable.OVAL
            }
            layoutParams = LinearLayout.LayoutParams(dpf(40), dpf(40))
        }
        head.addView(badge)

        val titleBox = LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpf(14), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleBox.addView(TextView(s).apply {
            text = "你是否遇到危险？"
            setTextColor(p.error)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            includeFontPadding = false
        })
        titleBox.addView(TextView(s).apply {
            text = "当前没有检测到可疑应用"
            setTextColor(p.onSurfaceVar)
            textSize = 12f
            includeFontPadding = false
            setPadding(0, dpf(3), 0, 0)
        })
        head.addView(titleBox)
        card.addView(head)

        // ---- 说明 ----
        card.addView(TextView(s).apply {
            text = "如果设备正被锁住或被其他应用控制，可以从列表里找出它。"
            setTextColor(p.onSurfaceVar)
            textSize = 13f
            includeFontPadding = false
            setPadding(0, dpf(16), 0, dpf(16))
        })

        // ---- 主按钮：选择应用 ----
        card.addView(actionButton(s, "选择可疑应用", p.onPrimary, p.primary, dpf) {
            openPickerForDanger(s, p)
        })

        // ---- 次按钮：忽略 ----
        card.addView(textButton(s, "忽略", p.onSurfaceVar, dpf) {
            dismiss()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpf(44)
            ).apply { topMargin = dpf(8) }
        })

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.CENTER
            leftMargin = dpf(22)
            rightMargin = dpf(22)
        }
        mask.addView(card, lp)
        return mask
    }

    /**
     * 危险模式下打开应用选择器。
     *
     * 选中应用后，回到正常处置面板（带强制删除 / 隔离等完整选项），
     * 因为那时已经有明确目标了。
     */
    /**
     * 危险模式下打开应用选择器。
     *
     * ## 关键：不要 dismiss 再重开
     *
     * 之前写成 dismiss() + busy.set(true)，中间有个空窗：
     * dismiss 把 busy 置 false → 其它入口（watchdog / 广播重入）看到空闲
     *   就会再调一次 showDanger → 面板被覆盖 → 用户点的是旧视图 → 点不动。
     * 实测日志里一秒能打十几次「选择器已显示」，就是这个问题。
     *
     * 现在改成：先把旧视图从 WindowManager 摘掉，但不碰 busy 状态，
     * 挂上新视图后保持 busy=true。整个替换是原子的。
     */
    /**
     * 危险模式下打开应用选择器 —— 完全复用 openPicker 的那套组件。
     *
     * 区别只有两点：
     *   1. foregroundPkg 传 null（此刻没有前台目标）
     *   2. 选中后不是直接处置，而是弹完整处置面板让用户确认
     *
     * 视图替换用 container.removeAllViews() 原地换内容，
     * 不销毁窗口 —— 这样点击立刻响应，用户感知是「页面切换」而不是「重新弹窗」。
     */
    private fun openPickerForDanger(s: AccessibilityService, p: Palette) {
        val container = root as? FrameLayout ?: run {
            ProtectLog.log(s, "OVL", "危险选择器: root 不是 FrameLayout")
            return
        }
        val d = s.resources.displayMetrics.density
        val dpf: (Int) -> Int = { v -> (v * d).toInt() }

        // 立刻清空旧内容，让用户看到切换
        container.removeAllViews()

        val picker = AppPickerView.build(
            s = s,
            foregroundPkg = null,
            p = p,
            onPick = { entry, kind ->
                AppLogger.i(TAG, "danger picker -> $kind ${entry.pkg}")
                main.post {
                    runCatching {
                        dismiss()
                        main.postDelayed({
                            runCatching {
                                show(s, entry.pkg, entry.label, "手动选择", "rescue")
                            }
                        }, 150L)
                    }
                }
            },
            onToggleWhitelist = { entry ->
                Thread {
                    val now = mio.lock.kill.core.guard.WhitelistStore.load(s)
                    val added = if (now.contains(entry.pkg)) {
                        mio.lock.kill.core.guard.WhitelistStore.remove(s, entry.pkg)
                    } else {
                        mio.lock.kill.core.guard.WhitelistStore.add(s, entry.pkg)
                    }
                    AppLogger.i(TAG, "danger whitelist toggle ${entry.pkg} -> $added")
                    main.post {
                        toast(s, if (added) "已加入忽略" else "已取消忽略")
                        runCatching { openPickerForDanger(s, p) }
                    }
                }.start()
            },
            // 返回：回「你是否遇到危险」面板
            onClose = {
                runCatching {
                    dismiss()
                    main.postDelayed({
                        runCatching { showDanger(s) }
                    }, 120L)
                }
            }
        )

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.CENTER
            leftMargin = dpf(16)
            rightMargin = dpf(16)
        }
        container.addView(picker, lp)

        ProtectLog.log(s, "OVL", "危险选择器已显示（复用 AppPickerView）")
    }


}
