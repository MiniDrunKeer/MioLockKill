package mio.lock.kill.core.protect

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.drawable.toBitmap
import mio.lock.kill.core.guard.WhitelistStore
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 面板里的"选择应用"视图。
 *
 * 过滤规则（默认视图）：
 *  - 当前前台应用
 *  - 挂着悬浮窗的应用
 *  - 开启了无障碍的应用
 *  - 白名单内的应用（标出来，方便取消）
 *  - 系统应用默认隐藏，点开关才显示
 *
 * 性能：清单收集、图标解码、排序全在后台线程，
 * 主线程只负责把行加进容器。
 */
internal object AppPickerView {

    private val main = Handler(Looper.getMainLooper())
    private val iconCache = HashMap<String, Bitmap?>()

    data class Entry(
        val pkg: String,
        val label: String,
        val hasOverlay: Boolean,
        val hasA11y: Boolean,
        val isSystem: Boolean,
        val isRunning: Boolean,
        val isWhitelisted: Boolean
    ) {
        /** 默认视图是否展示 */
        val notable: Boolean get() = isRunning || hasOverlay || hasA11y || isWhitelisted
    }

    // ============================================================
    // 数据
    // ============================================================

    fun collect(context: Context, foregroundPkg: String?): List<Entry> {
        val pm = context.packageManager
        val overlay = packagesWithOverlay(context)
        val a11y = packagesWithA11y(context)
        val white = WhitelistStore.load(context)
        ProtectLog.log(context, "PICK", "基础信息已取")
        val running = runningPackages(context)
        ProtectLog.log(context, "PICK", "运行中已取 " + running.size)
        val self = context.packageName

        val apps = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())

        return apps.asSequence()
            .filter { it.packageName != self && !it.packageName.startsWith("$self.") }
            .map { ai ->
                Entry(
                    pkg = ai.packageName,
                    label = runCatching { pm.getApplicationLabel(ai).toString() }
                        .getOrDefault(ai.packageName),
                    isRunning = running.contains(ai.packageName),
                    hasOverlay = overlay.contains(ai.packageName),
                    hasA11y = a11y.contains(ai.packageName),
                    isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                        (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
                    isWhitelisted = white.contains(ai.packageName)
                )
            }
            .sortedWith(
                compareByDescending<Entry> { it.pkg == foregroundPkg }
                    .thenByDescending { it.hasOverlay }
                    .thenByDescending { it.hasA11y }
                    .thenByDescending { it.isWhitelisted }
                    .thenBy { it.label }
            )
            .toList()
    }

    fun packagesWithOverlay(context: Context): Set<String> = runCatching {
        val a11y = context as? AccessibilityService ?: return@runCatching emptySet<String>()
        a11y.windows
            .filter {
                it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY ||
                    it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM
            }
            .mapNotNull { it.root?.packageName?.toString() }
            .toSet()
    }.getOrDefault(emptySet())

    fun packagesWithA11y(context: Context): Set<String> = runCatching {
        val raw = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return@runCatching emptySet<String>()
        raw.split(':')
            .mapNotNull { it.substringBefore('/').takeIf { s -> s.isNotBlank() } }
            .toSet()
    }.getOrDefault(emptySet())

    // ============================================================
    // 运行状态判定
    // ============================================================
    // 运行中列表缓存：短时间内多次打开列表不必重跑 dumpsys
    @Volatile
    private var runningCache: Set<String>? = null
    @Volatile
    private var runningCacheAt: Long = 0L
    private const val RUNNING_TTL_MS = 15000L

    /**
     * 当前有哪些应用在运行（前台 + 后台进程）。
     *
     * 主路径是 dumpsys activity processes（走 Stellar/shell），
     * 单次输出 1MB 左右、0.5~1 秒，所以做了 15 秒缓存，
     * 避免每次打开列表都重新跑一遍把界面卡在"正在读取"。
     */
    fun runningPackages(context: Context): Set<String> {
        // 缓存命中
        val now = System.currentTimeMillis()
        runningCache?.let {
            if (now - runningCacheAt < RUNNING_TTL_MS) {
                ProtectLog.log(context, "RUN", "命中缓存 " + it.size + " 个")
                return it
            }
        }

        val result = runCatching {
            val set = HashSet<String>()
            val dump = ScriptIo.exec("dumpsys activity processes 2>/dev/null")
            if (!dump.isNullOrBlank()) {
                val re = Regex(
                    """\d+:([a-zA-Z0-9_]+(?:\.[a-zA-Z0-9_]+)+)(?::[a-zA-Z0-9_.]+)?/u\d+a\d+"""
                )
                for (m in re.findAll(dump)) {
                    val pkg = m.groupValues[1]
                    if (pkg.contains('.')) set.add(pkg)
                }
            }
            ProtectLog.log(
                context, "RUN",
                "dumpsys=" + (dump?.length ?: -1) + " 解析出 " + set.size
            )
            set
        }.getOrDefault(HashSet())

        // 本地兜底：悬浮窗 / 无障碍 / 自己的进程
        runCatching { result.addAll(packagesWithOverlay(context)) }
        runCatching {
            val raw = android.provider.Settings.Secure.getString(
                context.contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
            raw?.split(':')?.forEach { s ->
                val p = s.substringBefore('/')
                if (p.isNotBlank()) result.add(p)
            }
        }

        runningCache = result
        runningCacheAt = now
        ProtectLog.log(context, "RUN", "运行中合计 " + result.size + " 个")
        return result
    }
    private fun iconOf(context: Context, pkg: String): Bitmap? {
        if (iconCache.containsKey(pkg)) return iconCache[pkg]
        val bmp = runCatching {
            val d: Drawable = context.packageManager.getApplicationIcon(pkg)
            d.toBitmap(64, 64)
        }.getOrNull()
        iconCache[pkg] = bmp
        return bmp
    }

    // ============================================================
    // 视图
    // ============================================================

    fun build(
        s: AccessibilityService,
        p: ProtectOverlay.Palette,
        foregroundPkg: String?,
        onPick: (Entry, SuspectActions.Kind) -> Unit,
        onToggleWhitelist: (Entry) -> Unit,
        onClose: () -> Unit
    ): View {
        val d = s.resources.displayMetrics.density
        val dpf: (Int) -> Int = { v -> (v * d).toInt() }

        val root = LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpf(16), dpf(16), dpf(16), dpf(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(p.surfaceHigh)
                cornerRadius = dpf(26).toFloat()
            }
        }

        // ---- 标题 ----
        val head = LinearLayout(s).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(s).apply {
            text = "选择应用"
            setTextColor(p.onSurface)
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        head.addView(title)
        root.addView(head)

        // 返回按钮：回到主面板，不是关闭浮层。
        // 做成描边胶囊，比纯文字明显，避免被当成"关闭"。
        val backBtn = TextView(s).apply {
            text = "← 返回主面板"
            setTextColor(p.primary)
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dpf(14), dpf(9), dpf(14), dpf(9))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0x00000000)
                setStroke(dpf(1), p.primary)
                cornerRadius = dpf(15).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpf(10) }
            isClickable = true
            setOnClickListener { onClose() }
        }
        root.addView(backBtn)

        // ---- 搜索 ----
        val search = EditText(s).apply {
            hint = "搜索应用名或包名"
            setHintTextColor(p.onSurfaceVar)
            setTextColor(p.onSurface)
            textSize = 14f
            setSingleLine()
            setPadding(dpf(14), dpf(11), dpf(14), dpf(11))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(p.surface)
                cornerRadius = dpf(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpf(12) }

            // 输入相关：显式允许输入法，点击时主动要焦点
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH

            setOnClickListener {
                requestFocus()
                val imm = s.getSystemService(Context.INPUT_METHOD_SERVICE)
                    as? android.view.inputmethod.InputMethodManager
                imm?.showSoftInput(this, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
            }
        }
        root.addView(search)

        // ---- 两个开关并排 ----
        var showAll = false
        var showSystem = false

        val switchRow = LinearLayout(s).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpf(10) }
        }

        fun chip(text: String, active: Boolean): TextView = TextView(s).apply {
            this.text = text
            setTextColor(if (active) p.onPrimaryContainer else p.onSurfaceVar)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dpf(10), dpf(10), dpf(10), dpf(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (active) p.primaryContainer else 0x00000000)
                if (!active) setStroke(dpf(1), p.outline)
                cornerRadius = dpf(13).toFloat()
            }
            isClickable = true
            isFocusable = true
        }

        val allChip = chip("全部应用", false)
        val sysChip = chip("显示系统", false)
        // 只有左边那个留间距，右边贴边，保证两个点击区域都完整
        switchRow.addView(allChip, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ).apply { rightMargin = dpf(8) })
        switchRow.addView(sysChip, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ))
        root.addView(switchRow)

        // ---- 列表 ----
        val listBox = LinearLayout(s).apply { orientation = LinearLayout.VERTICAL }
        // 列表容器：给一个明确的高度上限。
        // 原来用 weight=1f + 高度 0，要求父容器高度有界；
        // 而面板容器是 WRAP_CONTENT，weight 不生效，列表会被压成 0 高。
        val screenH = s.resources.displayMetrics.heightPixels
        val scroll = ScrollView(s).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (screenH * 0.5f).toInt()
            ).apply { topMargin = dpf(10) }
            addView(listBox)
        }
        root.addView(scroll)

        listBox.addView(TextView(s).apply {
            text = "正在读取应用…"
            setTextColor(p.onSurfaceVar)
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, dpf(28), 0, dpf(28))
        })

        var all: List<Entry> = emptyList()
        var keyword = ""

        fun filtered(): List<Entry> {
            val kw = keyword.trim().lowercase()
            return all.asSequence()
                // 系统应用开关：关着就一个都不显示，开着才放出来
                .filter { if (showSystem) true else !it.isSystem }
                // 全部应用开关：关着只看运行中，开着看全部已安装
                .filter {
                    if (showAll) true
                    else it.isRunning || it.pkg == foregroundPkg
                }
                .filter {
                    kw.isEmpty() ||
                        it.label.lowercase().contains(kw) ||
                        it.pkg.lowercase().contains(kw)
                }
                .toList()
        }

        fun renderRows() {
            listBox.removeAllViews()
            val shown = filtered()

            if (shown.isEmpty()) {
                listBox.addView(TextView(s).apply {
                    text = if (showAll) "没有匹配的应用"
                    else "当前没有运行中的应用\n点「全部应用」查看已安装列表"
                    setTextColor(p.onSurfaceVar)
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setPadding(dpf(10), dpf(30), dpf(10), dpf(30))
                })
                return
            }

            for (e in shown) {
                listBox.addView(row(s, p, dpf, e, onPick, onToggleWhitelist))
            }
            scroll.scrollTo(0, 0)
        }

        Thread {
            ProtectLog.log(s, "PICK", "线程启动，开始 collect")
            val loaded = runCatching { collect(s, foregroundPkg) }
                .onFailure {
                    ProtectLog.log(
                        s, "PICK",
                        "collect 异常: " + it.javaClass.simpleName + " " + it.message
                    )
                }
                .getOrDefault(emptyList())

            ProtectLog.log(s, "PICK", "collect 完成 size=" + loaded.size)

            // 预解码前几十个图标，避免列表滚动时卡
            for (e in loaded.filter { it.notable }.take(40)) iconOf(s, e.pkg)

            main.post {
                ProtectLog.log(s, "PICK", "回到主线程，准备渲染")
                all = loaded
                val runningCount = loaded.count { it.isRunning || it.pkg == foregroundPkg }
                title.text = "选择应用（运行中 $runningCount / 共 ${loaded.size}）"
                renderRows()
                ProtectLog.log(s, "PICK", "渲染完成 子view=" + listBox.childCount)
            }
        }.apply { name = "picker-load"; isDaemon = true }.start()

        // ---- 交互 ----
        // 只改颜色 / 描边，不重建 background 对象：
        // 重建会让点击态闪一下，某些 ROM 上还会连带影响触摸反馈。
        fun paintChip(v: TextView, active: Boolean) {
            v.setTextColor(if (active) p.onPrimaryContainer else p.onSurfaceVar)
            (v.background as? android.graphics.drawable.GradientDrawable)?.let { g ->
                g.setColor(if (active) p.primaryContainer else 0x00000000)
                g.setStroke(dpf(1), if (active) p.primaryContainer else p.outline)
            }
        }

        fun refreshChips() {
            allChip.text = if (showAll) "只看运行中" else "全部应用"
            sysChip.text = if (showSystem) "隐藏系统" else "显示系统"
            paintChip(allChip, showAll)
            paintChip(sysChip, showSystem)
        }

        allChip.setOnClickListener {
            showAll = !showAll
            refreshChips()
            renderRows()
        }
        sysChip.setOnClickListener {
            showSystem = !showSystem
            refreshChips()
            renderRows()
        }

        // 首次着一下色，保证初始态和变量一致
        refreshChips()
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, d2: Int) {}
            override fun onTextChanged(c: CharSequence?, a: Int, b: Int, d2: Int) {}
            override fun afterTextChanged(e: Editable?) {
                keyword = e?.toString().orEmpty()
                if (all.isNotEmpty()) renderRows()
            }
        })

        return root
    }

    // ============================================================
    // 单行
    // ============================================================

    private fun row(
        s: AccessibilityService,
        p: ProtectOverlay.Palette,
        dpf: (Int) -> Int,
        e: Entry,
        onPick: (Entry, SuspectActions.Kind) -> Unit,
        onToggleWhitelist: (Entry) -> Unit
    ): View {
        val box = LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpf(12), dpf(12), dpf(12), dpf(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(p.surface)
                cornerRadius = dpf(16).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpf(8) }
        }

        val top = LinearLayout(s).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val icon = iconOf(s, e.pkg)
        top.addView(ImageView(s).apply {
            if (icon != null) setImageBitmap(icon)
            else setImageResource(android.R.drawable.sym_def_app_icon)
            layoutParams = LinearLayout.LayoutParams(dpf(38), dpf(38))
        })

        val col = LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpf(12), 0, dpf(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(s).apply {
            text = e.label
            setTextColor(p.onSurface)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            includeFontPadding = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        col.addView(TextView(s).apply {
            text = e.pkg
            setTextColor(p.onSurfaceVar)
            textSize = 10.5f
            includeFontPadding = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dpf(3), 0, 0)
        })

        val tags = buildList {
            if (e.isRunning) add("运行中")
            if (e.hasOverlay) add("悬浮窗")
            if (e.hasA11y) add("无障碍")
            if (e.isWhitelisted) add("已忽略")
            if (e.isSystem) add("系统")
        }
        if (tags.isNotEmpty()) {
            val danger = e.hasOverlay || e.hasA11y
            col.addView(TextView(s).apply {
                text = tags.joinToString(" · ")
                setTextColor(if (danger) p.onErrorContainer else p.onSurfaceVar)
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                includeFontPadding = false
                setPadding(dpf(6), dpf(3), dpf(6), dpf(3))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(if (danger) p.errorContainer else p.surfaceHigh)
                    cornerRadius = dpf(6).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpf(4) }
            })
        }

        top.addView(col)
        box.addView(top)

        // ---- 操作 ----
        val actions = LinearLayout(s).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dpf(10), 0, 0)
        }

        actions.addView(btn(s, p, dpf, "删除", p.onError, p.error, 1.2f) {
            onPick(e, SuspectActions.Kind.UNINSTALL)
        })
        actions.addView(btn(s, p, dpf, "隔离", p.onPrimary, p.primary, 1.2f) {
            onPick(e, SuspectActions.Kind.QUARANTINE)
        })
        actions.addView(btn(
            s, p, dpf,
            if (e.isWhitelisted) "取消忽略" else "忽略",
            p.onSurfaceVar, 0, 1.3f
        ) {
            onToggleWhitelist(e)
        })

        box.addView(actions)
        return box
    }

    private fun btn(
        s: AccessibilityService,
        p: ProtectOverlay.Palette,
        dpf: (Int) -> Int,
        label: String,
        textColor: Int,
        fillColor: Int,
        weight: Float,
        onClick: () -> Unit
    ): View = TextView(s).apply {
        text = label
        setTextColor(textColor)
        textSize = 13f
        setTypeface(null, Typeface.BOLD)
        gravity = Gravity.CENTER
        includeFontPadding = false
        setPadding(dpf(8), dpf(9), dpf(8), dpf(9))
        background = android.graphics.drawable.GradientDrawable().apply {
            if (fillColor != 0) {
                setColor(fillColor)
            } else {
                setColor(0x00000000)
                setStroke(dpf(1), p.outline)
            }
            cornerRadius = dpf(14).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(0, dpf(36), weight).apply {
            leftMargin = dpf(6)
        }
        isClickable = true
        setOnClickListener { onClick() }
    }
}
