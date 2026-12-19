package dev.stellar.hijack

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import mio.lock.kill.MyAccessibilityService
import roro.stellar.manager.adb.AdbPairingClient
import roro.stellar.manager.adb.PreferenceAdbKeyStore
import roro.stellar.manager.adb.AdbKey
import java.util.concurrent.Executors

/**
 * 无障碍自动配对。
 *
 * 逻辑移植自澪栀的 AutoPairing：
 *   1. 打开开发者选项 → 无线调试页
 *   2. 没开的话先把开关点上
 *   3. 点「使用配对码配对设备」
 *   4. 无障碍读配对码 + 端口
 *   5. 自动发起配对握手
 *
 * 澪御这边用的是自己的 MyAccessibilityService（有 getInstance() + readPairingInfo()）
 * 和底层的 AdbPairingClient。
 */
object AutoPairing {

    private const val POLL_INTERVAL = 500L
    private const val SETTLE_DELAY = 1800L
    private const val SCROLL_TRIES = 8
    private const val POLL_TIMES = 40

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()

    @Volatile
    private var running = false

    @Volatile
    private var cancelled = false

    fun isRunning(): Boolean = running

    fun cancel() {
        cancelled = true
    }

    /** 无障碍服务是否已经绑定 */
    fun isAccessibilityEnabled(context: Context): Boolean {
        if (MyAccessibilityService.getInstance() != null) return true
        val enabled = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        }.getOrNull() ?: return false

        val name = "${context.packageName}/${MyAccessibilityService::class.java.name}"
        val shortName = "${context.packageName}/.MyAccessibilityService"
        return enabled.split(':').any {
            it.equals(name, true) || it.equals(shortName, true)
        }
    }

    fun isWirelessAdbEnabled(context: Context): Boolean = runCatching {
        Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled") == 1
    }.getOrDefault(false)

    /**
     * 开始自动配对。
     *
     * @param onLog 进度回调
     * @param onDone 结束回调 (成功 / 失败)
     */
    fun start(
        context: Context,
        onLog: (String) -> Unit,
        onDone: (Boolean) -> Unit
    ) {
        if (running) return
        running = true
        cancelled = false

        val app = context.applicationContext

        if (!isAccessibilityEnabled(app)) {
            // 没开无障碍：直接带去设置页申请，而不是只报一句失败
            onLog("未开启无障碍，正在跳转到系统设置…")
            runCatching {
                mio.lock.kill.core.accessibility.AccessibilityHelper(app).openAccessibilitySettings()
            }
            finish(onDone, false)
            return
        }
        val service = MyAccessibilityService.getInstance()
        if (service == null) {
            onLog("无障碍服务未绑定，请关闭再重新开启")
            runCatching {
                mio.lock.kill.core.accessibility.AccessibilityHelper(app).openAccessibilitySettings()
            }
            finish(onDone, false)
            return
        }

        onLog("开始自动配对…")
        openWirelessDebug(app)

        main.postDelayed({
            if (cancelled) return@postDelayed finish(onDone, false)
            clickWirelessEntry(app, service, onLog, onDone, 0)
        }, SETTLE_DELAY)
    }

    private fun finish(onDone: (Boolean) -> Unit, ok: Boolean) {
        running = false
        main.post { onDone(ok) }
    }

    // ==================== 1. 打开无线调试页 ====================

    private fun openWirelessDebug(context: Context) {
        val candidates = listOf(
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
            },
            Intent("android.settings.WIRELESS_DEBUGGING_SETTINGS"),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            val ok = runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (ok) return
        }
    }

    // ==================== 2. 找无线调试入口 ====================

    private fun clickWirelessEntry(
        context: Context,
        service: MyAccessibilityService,
        onLog: (String) -> Unit,
        onDone: (Boolean) -> Unit,
        attempt: Int
    ) {
        if (cancelled) return finish(onDone, false)

        val root = service.rootInActiveWindow()
        val entry = findWirelessEntry(root)

        if (entry != null) {
            if (!isWirelessAdbEnabled(context)) {
                onLog("② 无线调试未开启，先打开开关")
                val sw = findSwitchNear(root)
                if (sw != null && !sw.isChecked) {
                    click(sw)
                } else {
                    click(entry)
                }
                waitSwitchOn(context, onLog) { ok ->
                    if (cancelled) return@waitSwitchOn finish(onDone, false)
                    if (!ok) {
                        onLog("✗ 开关没能打开，请手动开启无线调试后重试")
                        return@waitSwitchOn finish(onDone, false)
                    }
                    onLog("✓ 无线调试已打开")
                    clickWirelessEntry(context, service, onLog, onDone, attempt + 1)
                }
                return
            }

            onLog("① 进入无线调试页")
            click(entry)
            main.postDelayed({
                if (cancelled) return@postDelayed finish(onDone, false)
                locateAndPair(context, service, onLog, onDone)
            }, SETTLE_DELAY)
            return
        }

        if (attempt >= SCROLL_TRIES) {
            onLog("找不到「无线调试」入口，请手动进入后重试")
            return finish(onDone, false)
        }

        // 先试「系统」分类
        if (attempt == 0) {
            val systemEntry = findByGroups(root, listOf("系统"), emptyList())
            if (systemEntry != null) {
                onLog("进入「系统」分类")
                click(systemEntry)
                main.postDelayed({
                    clickWirelessEntry(context, service, onLog, onDone, attempt + 1)
                }, SETTLE_DELAY)
                return
            }
        }

        onLog("查找无线调试入口…(${attempt + 1}/$SCROLL_TRIES)")
        val scrollable = deepestScrollable(root)
        scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)

        main.postDelayed({
            clickWirelessEntry(context, service, onLog, onDone, attempt + 1)
        }, POLL_INTERVAL)
    }

    // ==================== 3. 等开关打开 ====================

    private fun waitSwitchOn(
        context: Context,
        onLog: (String) -> Unit,
        tries: Int = 16,
        onResult: (Boolean) -> Unit
    ) {
        if (isWirelessAdbEnabled(context)) {
            onResult(true)
            return
        }
        if (tries <= 0) {
            onResult(false)
            return
        }
        main.postDelayed({
            waitSwitchOn(context, onLog, tries - 1, onResult)
        }, POLL_INTERVAL)
    }

    // ==================== 4. 找到配对入口 ====================

    private fun locateAndPair(
        context: Context,
        service: MyAccessibilityService,
        onLog: (String) -> Unit,
        onDone: (Boolean) -> Unit
    ) {
        findPairEntryWithScroll(context, service, onLog, onDone, 0)
    }

    private fun findPairEntryWithScroll(
        context: Context,
        service: MyAccessibilityService,
        onLog: (String) -> Unit,
        onDone: (Boolean) -> Unit,
        attempt: Int
    ) {
        if (cancelled) return finish(onDone, false)
        if (attempt >= SCROLL_TRIES) {
            onLog("向下查找结束，没找到配对入口")
            return finish(onDone, false)
        }

        onLog("向下查找入口…(${attempt + 1}/$SCROLL_TRIES)")

        val root = service.rootInActiveWindow()
        val entry = findPairEntry(root)

        if (entry != null) {
            onLog("③ 找到配对入口，点击")
            click(entry)
            main.postDelayed({
                if (cancelled) return@postDelayed finish(onDone, false)
                onLog("④ 读取配对码…")
                readAndPair(service, onLog, onDone)
            }, SETTLE_DELAY)
            return
        }

        val scrollable = deepestScrollable(root)
        scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)

        main.postDelayed({
            findPairEntryWithScroll(context, service, onLog, onDone, attempt + 1)
        }, POLL_INTERVAL)
    }

    // ==================== 5. 读配对码 + 配对 ====================

    private fun readAndPair(
        service: MyAccessibilityService,
        onLog: (String) -> Unit,
        onDone: (Boolean) -> Unit
    ) {
        var tries = 0

        fun poll() {
            if (cancelled) return finish(onDone, false)
            if (tries >= POLL_TIMES) {
                onLog("读取配对码超时")
                return finish(onDone, false)
            }
            tries++

            val info = service.readPairingInfo()
            val code = info?.getOrNull(0).orEmpty()
            val addr = info?.getOrNull(1).orEmpty()

            if (code.length == 6 && addr.isNotBlank()) {
                val port = addr.substringAfterLast(":", "").toIntOrNull() ?: 0
                onLog("⑤ 读到配对码，配对端口 $port")
                onLog("⑥ 开始配对握手…")

                io.execute {
                    val ok = runCatching {
                        val key = AdbKey(PreferenceAdbKeyStore(
                            service.applicationContext.getSharedPreferences("adb", Context.MODE_PRIVATE)
                        ), "stellar")
                        AdbPairingClient("127.0.0.1", port, code, key).use { client ->
                            client.start()
                        }
                    }.getOrElse {
                        onLog("配对异常 ${it.javaClass.simpleName}: ${it.message}")
                        false
                    }

                    onLog(if (ok) "配对成功" else "配对失败，请重试")
                    main.post { finish(onDone, ok) }
                }
                return
            }

            if (tries % 5 == 0) {
                onLog("④ 尚未读到配对码…($tries/$POLL_TIMES)")
            }

            main.postDelayed({ poll() }, POLL_INTERVAL)
        }

        poll()
    }

    // ==================== 工具 ====================

    private fun click(node: AccessibilityNodeInfo?) {
        if (node == null) return
        runCatching {
            var cur: AccessibilityNodeInfo? = node
            var depth = 0
            while (cur != null && depth < 5) {
                if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
                cur = cur.parent
                depth++
            }
        }
    }

    private fun findWirelessEntry(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        return findByText(root, listOf("无线调试")) ?: findByText(root, listOf("Wireless debugging"))
    }

    private fun findSwitchNear(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        val entry = findWirelessEntry(root) ?: return null
        // 同一个父节点下找 Switch
        var p = entry.parent
        var depth = 0
        while (p != null && depth < 4) {
            val sw = findSwitch(p)
            if (sw != null) return sw
            p = p.parent
            depth++
        }
        return null
    }

    private fun findSwitch(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.className?.toString()?.contains("Switch") == true) return node
        for (i in 0 until node.childCount) {
            val c = findSwitch(node.getChild(i))
            if (c != null) return c
        }
        return null
    }

    private fun findPairEntry(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        val texts = listOf("使用配对码配对设备", "使用配对码", "Pair device with pairing code")
        return findByText(root, texts)
    }

    private fun findByText(root: AccessibilityNodeInfo?, texts: List<String>): AccessibilityNodeInfo? {
        if (root == null) return null
        val t = safeText(root)
        if (t != null) {
            for (want in texts) {
                if (t.contains(want)) return root
            }
        }
        for (i in 0 until root.childCount) {
            val c = findByText(root.getChild(i), texts)
            if (c != null) return c
        }
        return null
    }

    private fun findByGroups(
        root: AccessibilityNodeInfo?,
        groups: List<String>,
        exclude: List<String>
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        val t = safeText(root)
        if (t != null) {
            if (groups.any { t.contains(it) } && exclude.none { t.contains(it) }) return root
        }
        for (i in 0 until root.childCount) {
            val c = findByGroups(root.getChild(i), groups, exclude)
            if (c != null) return c
        }
        return null
    }

    private fun deepestScrollable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        var best: AccessibilityNodeInfo? = node
        for (i in 0 until node.childCount) {
            val c = deepestScrollable(node.getChild(i))
            if (c != null) best = c
        }
        return if (node.isScrollable) node else best
    }

    private fun safeText(node: AccessibilityNodeInfo?): String? {
        if (node == null) return null
        val t = node.text?.toString()?.trim()
        if (!t.isNullOrEmpty()) return t
        return node.contentDescription?.toString()?.trim()
    }
}
