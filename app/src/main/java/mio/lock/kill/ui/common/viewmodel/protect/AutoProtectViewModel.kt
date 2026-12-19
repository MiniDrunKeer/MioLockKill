package mio.lock.kill.ui.common.viewmodel.protect

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.accessibility.AccessibilityHelper
import com.dokar.sonner.ToastType
import mio.lock.kill.core.autodetect.AutoDetectService
import mio.lock.kill.core.keepalive.KeepAliveManager
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.MyApplication
import mio.lock.kill.core.wallpaper.WallpaperProtectManager
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

sealed interface AutoProtectAction {
    data object ToggleProtection : AutoProtectAction
    data object EnableKeepAlive : AutoProtectAction
    data object DisableKeepAlive : AutoProtectAction
    data class ToggleVolumeDetect(val enabled: Boolean) : AutoProtectAction
    data class ToggleWallpaperDetect(val enabled: Boolean) : AutoProtectAction
    data class UpdateAutoConfirmSeconds(val seconds: Int) : AutoProtectAction
    data class ToggleOverlayDetect(val enabled: Boolean) : AutoProtectAction
    data class ToggleA11yOverlayDetect(val enabled: Boolean) : AutoProtectAction
    data class ToggleShowBlockEffect(val enabled: Boolean) : AutoProtectAction
    data object ClearRecords : AutoProtectAction
    data class ToggleAppAction(val action: AppAction) : AutoProtectAction
    data class MoveAppActionUp(val action: AppAction) : AutoProtectAction
    data class MoveAppActionDown(val action: AppAction) : AutoProtectAction
}

sealed interface AutoProtectEvent {
    data class ShowToast(
        val message: String,
        val type: com.dokar.sonner.ToastType = com.dokar.sonner.ToastType.Normal
    ) : AutoProtectEvent
}

data class AutoProtectState(
    val isActive: Boolean = false,
    val isStarting: Boolean = false,
    val volumeDetectEnabled: Boolean = true,
    val wallpaperDetectEnabled: Boolean = true,
    val autoConfirmSeconds: Int = 5,
    val detectedToday: Int = 0,
    val blockedToday: Int = 0,
    val wallpaperProtectEnabled: Boolean = false,
    val hasProtectedWallpaper: Boolean = false,
    val overlayDetectEnabled: Boolean = true,
    val a11yOverlayDetectEnabled: Boolean = true,
    val enabledActions: List<AppAction> = AppAction.defaultSequence(),
    val keepAliveEnabled: Boolean = false,
    val showBlockEffect: Boolean = true,
    val records: List<AutoProtectRecord> = emptyList()
)

class AutoProtectViewModel : ViewModel() {

    private val _state = MutableStateFlow(AutoProtectState())
    val state: StateFlow<AutoProtectState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<AutoProtectEvent>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<AutoProtectEvent> = _events.asSharedFlow()

    private val lockKillerPrefs by lazy {
        MyApplication.instance!!.getSharedPreferences(
            "lock_killer_settings", Context.MODE_PRIVATE
        )
    }

    private val prefs by lazy {
        MyApplication.instance!!.getSharedPreferences(
            "auto_protect_prefs", Context.MODE_PRIVATE
        )
    }

    private var isReconciling = false
    private var lastReconcileTime = 0L

    init {
        loadFromPrefs()
        reconcileRunningState()
        loadWallpaperProtectStatus()
        loadRecords()
        val ctx = MyApplication.instance
        if (ctx != null) {
            _state.update {
                it.copy(
                    keepAliveEnabled = KeepAliveManager.isEnabled(
                        ctx, KeepAliveManager.Scope.AUTO_PROTECT
                    )
                )
            }
        }
        startStatsPolling()
    }

    fun dispatch(action: AutoProtectAction) {
        when (action) {
            AutoProtectAction.ToggleProtection -> toggleProtection()
            AutoProtectAction.EnableKeepAlive -> enableKeepAlive()
            AutoProtectAction.DisableKeepAlive -> disableKeepAlive()
            is AutoProtectAction.ToggleVolumeDetect -> setVolumeDetect(action.enabled)
            is AutoProtectAction.ToggleWallpaperDetect -> setWallpaperDetect(action.enabled)
            is AutoProtectAction.UpdateAutoConfirmSeconds -> setAutoConfirmSeconds(action.seconds)
            is AutoProtectAction.ToggleOverlayDetect -> setOverlayDetect(action.enabled)
            is AutoProtectAction.ToggleA11yOverlayDetect -> setA11yOverlayDetect(action.enabled)
            is AutoProtectAction.ToggleShowBlockEffect -> setShowBlockEffect(action.enabled)
            is AutoProtectAction.ClearRecords -> clearRecords()
            is AutoProtectAction.ToggleAppAction -> toggleAppAction(action.action)
            is AutoProtectAction.MoveAppActionUp -> moveAppActionUp(action.action)
            is AutoProtectAction.MoveAppActionDown -> moveAppActionDown(action.action)
        }
    }

    private fun loadFromPrefs() {
        _state.update {
            it.copy(
                isActive = prefs.getBoolean("auto_protect_active", false),
                volumeDetectEnabled = prefs.getBoolean("detect_volume", true),
                wallpaperDetectEnabled = prefs.getBoolean("detect_wallpaper", true),
                autoConfirmSeconds = prefs.getInt("auto_confirm_seconds", 5),
                detectedToday = prefs.getInt("detected_today", 0),
                blockedToday = prefs.getInt("blocked_today", 0),
                overlayDetectEnabled = prefs.getBoolean("detect_overlay", true),
                a11yOverlayDetectEnabled = prefs.getBoolean("detect_a11y_overlay", true),
                enabledActions = AppAction.parseSequence(prefs.getString("auto_action_sequence", null)),
                showBlockEffect = lockKillerPrefs.getBoolean("show_block_effect", true)
            )
        }
    }

    // ============================================================
    // reconcile
    // ============================================================
    fun reconcileRunningState() {
        val context = MyApplication.instance ?: return

        val now = System.currentTimeMillis()
        if (now - lastReconcileTime < 1500) {
            AppLogger.i("AutoProtect", "reconcile 太频繁，跳过")
            return
        }
        lastReconcileTime = now

        if (isReconciling) {
            AppLogger.i("AutoProtect", "已在恢复中，跳过")
            return
        }

        val wantActive = prefs.getBoolean("auto_protect_active", false)
        val reallyRunning = AutoDetectService.isRunning

        AppLogger.i(
            "AutoProtect",
            "reconcile: wantActive=$wantActive, reallyRunning=$reallyRunning"
        )

        when {
            wantActive && reallyRunning -> {
                _state.update { it.copy(isActive = true, isStarting = false) }
            }

            wantActive && !reallyRunning -> {
                isReconciling = true
                _state.update { it.copy(isActive = false, isStarting = true) }
                viewModelScope.launch {
                    try {
                        AppLogger.i("AutoProtect", "========== 开始恢复流程 ==========")

                        // ★ 一直尝试开启无障碍
                        val a11yOk = ensureAccessibility(context)
                        if (!a11yOk) {
                            AppLogger.e("AutoProtect", "无障碍最终未开启，放弃恢复")
                            _state.update { it.copy(isActive = false, isStarting = false) }
                            return@launch
                        }

                        // ★ 启动 AutoDetectService
                        AppLogger.i("AutoProtect", "无障碍就绪，启动 AutoDetectService")
                        val ok = runCatching {
                            AutoDetectService.start(context)
                        }.isSuccess

                        delay(500)
                        val started = AutoDetectService.isRunning

                        if (ok && started) {
                            _state.update { it.copy(isActive = true, isStarting = false) }
                            AppLogger.i("AutoProtect", "✓ 进程重启后已自动恢复自动防护")
                        } else {
                            prefs.edit().putBoolean("auto_protect_active", false).apply()
                            _state.update { it.copy(isActive = false, isStarting = false) }
                            AppLogger.w("AutoProtect", "✗ 自动防护恢复失败，已置为关闭")
                        }
                    } finally {
                        isReconciling = false
                    }
                }
            }

            !wantActive && reallyRunning -> {
                AutoDetectService.stop(context)
                _state.update { it.copy(isActive = false, isStarting = false) }
            }

            else -> {
                _state.update { it.copy(isActive = false, isStarting = false) }
            }
        }
    }

    // ============================================================
    // ★ 一直尝试开启无障碍，直到成功或超时
    // ============================================================
    private suspend fun ensureAccessibility(context: Context): Boolean {
        // 先看实例是否已经在
        if (MyAccessibilityService.getInstance() != null) {
            AppLogger.i("AutoProtect", "无障碍实例已存在，无需开启")
            return true
        }

        val helper = AccessibilityHelper(context)

        // 检查系统设置里是否已启用
        val systemEnabled = withContext(Dispatchers.IO) {
            runCatching { helper.isAccessibilityServiceEnabled() }.getOrDefault(false)
        }
        AppLogger.i("AutoProtect", "系统无障碍设置: enabled=$systemEnabled, instance=${
            MyAccessibilityService.getInstance() != null
        }")

        // 循环重试：最多 30 次（约 15 秒）
        val maxAttempts = 30
        for (attempt in 1..maxAttempts) {
            AppLogger.i("AutoProtect", "无障碍开启尝试 $attempt/$maxAttempts")

            // 每次尝试执行 enableAccessibilitySmart
            val err = runCatching {
                withContext(Dispatchers.IO) {
                    helper.enableAccessibilitySmart()
                }
            }.exceptionOrNull()
            if (err != null) {
                AppLogger.w("AutoProtect", "  enableAccessibilitySmart 异常: ${err.message}")
            }

            // 等 500ms 后检查实例
            delay(500)
            val instance = try {
                MyAccessibilityService.getInstance()
            } catch (e: Exception) {
                null
            }
            if (instance != null) {
                AppLogger.i("AutoProtect", "✓ 无障碍已开启（第 $attempt 次尝试）")
                return true
            }

            AppLogger.i("AutoProtect", "  第 $attempt 次未成功，实例仍为 null")
        }

        AppLogger.e("AutoProtect", "✗ 无障碍 $maxAttempts 次尝试后仍未开启")
        return false
    }

    // ============================================================
    // 极强保活
    // ============================================================
    private fun enableKeepAlive() {
        val context = MyApplication.instance ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val ok = KeepAliveManager.enable(context, KeepAliveManager.Scope.AUTO_PROTECT)
            withContext(Dispatchers.Main) {
                if (ok) {
                    _state.update { it.copy(keepAliveEnabled = true) }
                    _events.tryEmit(AutoProtectEvent.ShowToast("极强保活已开启", ToastType.Success))
                    AppLogger.i("AutoProtect", "极强保活已开启")
                } else {
                    _events.tryEmit(AutoProtectEvent.ShowToast("极强保活开启失败，请检查 Shizuku", ToastType.Error))
                    AppLogger.e("AutoProtect", "极强保活开启失败")
                }
            }
        }
    }

    private fun disableKeepAlive() {
        val context = MyApplication.instance ?: return
        viewModelScope.launch(Dispatchers.IO) {
            KeepAliveManager.disable(context, KeepAliveManager.Scope.AUTO_PROTECT)
            withContext(Dispatchers.Main) {
                _state.update { it.copy(keepAliveEnabled = false) }
                _events.tryEmit(AutoProtectEvent.ShowToast("极强保活已关闭"))
                AppLogger.i("AutoProtect", "极强保活已关闭")
            }
        }
    }

    // ============================================================
    // 事件组合
    // ============================================================
    private fun toggleAppAction(action: AppAction) {
        val current = _state.value.enabledActions.toMutableList()
        if (current.contains(action)) {
            if (current.size <= 1) {
                _events.tryEmit(AutoProtectEvent.ShowToast("至少保留一个处理事件", ToastType.Warning))
                return
            }
            current.remove(action)
        } else {
            current.add(action)
        }
        saveActions(current)
    }

    private fun moveAppActionUp(action: AppAction) {
        val current = _state.value.enabledActions.toMutableList()
        val index = current.indexOf(action)
        if (index > 0) {
            current.removeAt(index)
            current.add(index - 1, action)
            saveActions(current)
        }
    }

    private fun moveAppActionDown(action: AppAction) {
        val current = _state.value.enabledActions.toMutableList()
        val index = current.indexOf(action)
        if (index >= 0 && index < current.size - 1) {
            current.removeAt(index)
            current.add(index + 1, action)
            saveActions(current)
        }
    }

    private fun saveActions(actions: List<AppAction>) {
        prefs.edit().putString("auto_action_sequence", AppAction.serializeSequence(actions)).apply()
        _state.update { it.copy(enabledActions = actions) }
        AppLogger.i("AutoProtect", "处理事件: ${actions.joinToString(" → ") { it.label }}")
    }

    // ============================================================
    // 壁纸保护
    // ============================================================
    fun loadWallpaperProtectStatus() {
        val ctx = MyApplication.instance ?: return
        _state.update {
            it.copy(
                wallpaperProtectEnabled = WallpaperProtectManager.isEnabled(ctx),
                hasProtectedWallpaper = WallpaperProtectManager.hasSelectedWallpaper(ctx)
            )
        }
    }

    fun toggleWallpaperProtect(enabled: Boolean): Boolean {
        val ctx = MyApplication.instance ?: return false

        if (enabled && !WallpaperProtectManager.hasSelectedWallpaper(ctx)) {
            AppLogger.w("AutoProtect", "未选择保护壁纸，无法开启")
            return false
        }

        WallpaperProtectManager.setEnabled(ctx, enabled)
        _state.update { it.copy(wallpaperProtectEnabled = enabled) }
        return true
    }

    fun refreshWallpaperStatus() {
        loadWallpaperProtectStatus()
    }

    // ============================================================
    // 统计刷新 + 运行状态同步
    // ============================================================
    private fun startStatsPolling() {
        viewModelScope.launch {
            while (true) {
                refreshStats()
                syncRunningState()
                syncKeepAliveState()
                delay(1000)
            }
        }
    }

    private fun syncRunningState() {
        val realRunning = AutoDetectService.isRunning
        val current = _state.value.isActive
        if (current != realRunning && !_state.value.isStarting) {
            AppLogger.w("AutoProtect", "运行状态漂移: UI=$current, Real=$realRunning，已校正")
            _state.update { it.copy(isActive = realRunning) }
            if (!realRunning && current) {
                prefs.edit().putBoolean("auto_protect_active", false).apply()
            }
        }
    }

    private fun syncKeepAliveState() {
        val ctx = MyApplication.instance ?: return
        val realEnabled = KeepAliveManager.isEnabled(ctx, KeepAliveManager.Scope.AUTO_PROTECT)
        if (_state.value.keepAliveEnabled != realEnabled) {
            AppLogger.w(
                "AutoProtect",
                "极强保活状态漂移: UI=${_state.value.keepAliveEnabled}, Real=$realEnabled，已校正"
            )
            _state.update { it.copy(keepAliveEnabled = realEnabled) }
        }
    }

    fun refreshStats() {
        val detected = prefs.getInt("detected_today", 0)
        val blocked = prefs.getInt("blocked_today", 0)
        _state.update {
            if (it.detectedToday != detected || it.blockedToday != blocked) {
                it.copy(detectedToday = detected, blockedToday = blocked)
            } else {
                it
            }
        }
    }

    // ============================================================
    // 自动防护开关
    // ============================================================
    private fun toggleProtection() {
        val context = MyApplication.instance ?: return
        val reallyRunning = AutoDetectService.isRunning

        if (!reallyRunning) {
            _state.update { it.copy(isStarting = true) }
            viewModelScope.launch {
                try {
                    // ★ 一直尝试开启无障碍
                    val a11yOk = ensureAccessibility(context)
                    if (!a11yOk) {
                        _state.update { it.copy(isStarting = false) }
                        _events.tryEmit(AutoProtectEvent.ShowToast("无障碍未开启，无法启动", ToastType.Error))
                        return@launch
                    }

                    AppLogger.i("AutoProtect", "========== 准备启动 AutoDetectService ==========")
                    try {
                        AutoDetectService.start(context)
                        AppLogger.i("AutoProtect", "AutoDetectService.start() 调用成功")
                    } catch (e: Exception) {
                        AppLogger.e(
                            "AutoProtect",
                            "AutoDetectService.start() 失败: ${e.javaClass.simpleName}: ${e.message}"
                        )
                        throw e
                    }

                    delay(300)
                    val started = AutoDetectService.isRunning
                    if (!started) {
                        AppLogger.e("AutoProtect", "服务未进入运行状态，启动判定失败")
                        _state.update { it.copy(isStarting = false) }
                        _events.tryEmit(AutoProtectEvent.ShowToast("服务启动失败，请检查权限或系统限制", ToastType.Error))
                        return@launch
                    }

                    // ★ 关键：旧逻辑只起了 AutoDetectService，
                    //   真正的脚本防护（守护/救援/隔离/看门狗）在这里启动
                    //
                    // 加超时：脚本启动涉及多次 shell 往返，
                    // 万一某次卡住，不能让界面一直停在"正在开启"。
                    val protectOk = withContext(Dispatchers.IO) {
                        runCatching {
                            kotlinx.coroutines.withTimeoutOrNull(25_000L) {
                                mio.lock.kill.core.protect.ProtectCenter.start(context)
                            } ?: run {
                                AppLogger.w("AutoProtect", "ProtectCenter.start 超时(25s)")
                                false
                            }
                        }.getOrDefault(false)
                    }
                    prefs.edit().putBoolean("auto_protect_active", true).apply()
                    _state.update { it.copy(isActive = true, isStarting = false) }
                    AppLogger.i("AutoProtect", "自动防护已开启, 脚本防护=$protectOk")
                    _events.tryEmit(
                        AutoProtectEvent.ShowToast(
                            if (protectOk) "自动防护已开启" else "已开启检测，但脚本防护未启动（需 Shizuku/Root）",
                            if (protectOk) ToastType.Success else ToastType.Warning
                        )
                    )

                } catch (e: Exception) {
                    AppLogger.e(
                        "AutoProtect",
                        "启动失败: ${e.javaClass.simpleName}: ${e.message}"
                    )
                    _state.update { it.copy(isStarting = false) }
                    _events.tryEmit(AutoProtectEvent.ShowToast("启动失败: ${e.message}", ToastType.Error))
                }
            }
        } else {
            AutoDetectService.stop(context)

            // 一并停掉脚本防护，避免关了开关仍在后台拦截
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { mio.lock.kill.core.protect.ProtectCenter.stop(context) }
            }
            if (KeepAliveManager.isEnabled(context, KeepAliveManager.Scope.AUTO_PROTECT)) {
                viewModelScope.launch(Dispatchers.IO) {
                    KeepAliveManager.disable(context, KeepAliveManager.Scope.AUTO_PROTECT)
                    withContext(Dispatchers.Main) {
                        _state.update { it.copy(keepAliveEnabled = false) }
                        AppLogger.i("AutoProtect", "关闭自动防护，顺带关闭极强保活")
                    }
                }
            }

            prefs.edit().putBoolean("auto_protect_active", false).apply()
            _state.update { it.copy(isActive = false) }
            AppLogger.i("AutoProtect", "自动防护已关闭")
            _events.tryEmit(AutoProtectEvent.ShowToast("自动防护已关闭", ToastType.Error))
        }
    }

    private fun setVolumeDetect(enabled: Boolean) {
        prefs.edit().putBoolean("detect_volume", enabled).apply()
        _state.update { it.copy(volumeDetectEnabled = enabled) }
        AppLogger.i("AutoProtect", "音量检测: ${if (enabled) "开" else "关"}")
    }

    private fun setWallpaperDetect(enabled: Boolean) {
        prefs.edit().putBoolean("detect_wallpaper", enabled).apply()
        _state.update { it.copy(wallpaperDetectEnabled = enabled) }
        AppLogger.i("AutoProtect", "壁纸检测: ${if (enabled) "开" else "关"}")
    }

    private fun setAutoConfirmSeconds(seconds: Int) {
        prefs.edit().putInt("auto_confirm_seconds", seconds).apply()
        _state.update { it.copy(autoConfirmSeconds = seconds) }
    }

    private fun setOverlayDetect(enabled: Boolean) {
        prefs.edit().putBoolean("detect_overlay", enabled).apply()
        _state.update { it.copy(overlayDetectEnabled = enabled) }
        AppLogger.i("AutoProtect", "悬浮窗检测: ${if (enabled) "开" else "关"}")
    }

    fun loadRecords() {
        val ctx = MyApplication.instance ?: return
        _state.update { it.copy(records = AutoProtectRecordStore.load(ctx)) }
    }

    private fun clearRecords() {
        val ctx = MyApplication.instance ?: return
        AutoProtectRecordStore.clear(ctx)
        _state.update { it.copy(records = emptyList()) }
        _events.tryEmit(AutoProtectEvent.ShowToast("已清除所有记录", ToastType.Success))
    }

    private fun setShowBlockEffect(enabled: Boolean) {
        lockKillerPrefs.edit().putBoolean("show_block_effect", enabled).apply()
        _state.update { it.copy(showBlockEffect = enabled) }
        AppLogger.i("AutoProtect", "拦截动画: ${if (enabled) "开" else "关"}")
    }

    private fun setA11yOverlayDetect(enabled: Boolean) {
        prefs.edit().putBoolean("detect_a11y_overlay", enabled).apply()
        _state.update { it.copy(a11yOverlayDetectEnabled = enabled) }
        AppLogger.i("AutoProtect", "无障碍弹窗检测: ${if (enabled) "开" else "关"}")
    }

    // ============================================================
    // Shizuku 悬浮窗自动授权
    // ============================================================
// ============================================================
// Stellar 悬浮窗自动授权
// ============================================================
fun tryAutoGrantOverlayViaShizuku(): Boolean {
    val context = MyApplication.instance ?: return false

    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
        if (android.provider.Settings.canDrawOverlays(context)) return true
    } else {
        return true
    }

    return try {
        if (!roro.stellar.Stellar.pingBinder()) return false
        if (!roro.stellar.Stellar.checkSelfPermission("stellar")) return false

        val cmd = "appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow"
        val process = roro.stellar.Stellar.newProcess(
            arrayOf("sh", "-c", cmd), null, null
        ) ?: return false
        process.waitFor()

        Thread.sleep(300)
        android.provider.Settings.canDrawOverlays(context)
    } catch (e: Exception) {
        false
    }
}
}
