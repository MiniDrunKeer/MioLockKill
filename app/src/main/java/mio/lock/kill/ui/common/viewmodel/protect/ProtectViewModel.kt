package mio.lock.kill.ui.common.viewmodel.protect

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dokar.sonner.ToastType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.accessibility.AccessibilityHelper
import mio.lock.kill.core.auth.AuthModeManager
import mio.lock.kill.core.keepalive.KeepAliveManager
import mio.lock.kill.MainActivity
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.MyApplication
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import org.json.JSONArray
import roro.stellar.Stellar

class ProtectViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(ProtectUiState())
    val uiState: StateFlow<ProtectUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ProtectEvent>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<ProtectEvent> = _events.asSharedFlow()

    private val prefs by lazy {
        MyApplication.instance!!.getSharedPreferences(
            "protection_prefs", Context.MODE_PRIVATE
        )
    }

    private var isReconciling = false
    private var lastReconcileTime = 0L

    private var configSyncJob: Job? = null

    init {
        MyApplication.instance?.let { ctx ->
            val preferred = AuthModeManager.getPreferred(ctx)
            _uiState.update { it.copy(preferredAuthMode = preferred) }
            AppLogger.i("Protect", "init: preferredAuthMode=$preferred")
        }

        loadPersistedState()
        refreshAuthStatus()
        loadWhitelist()

        MyApplication.instance?.let { ctx ->
            _uiState.update {
                it.copy(
                    keepAliveEnabled = KeepAliveManager.isEnabled(
                        ctx, KeepAliveManager.Scope.PROTECT
                    )
                )
            }
        }

        reconcileProtectionState(force = true)
        startStatusPolling()
        startServiceConnectedPolling()
    }

    fun dispatch(action: ProtectViewAction) {
        when (action) {
            is ProtectViewAction.OpenSettings -> _events.tryEmit(ProtectEvent.OpenSettings)
            is ProtectViewAction.SelectApp -> _events.tryEmit(ProtectEvent.SelectApp)
            is ProtectViewAction.OpenApp -> openApp()
            is ProtectViewAction.UpdatePackage -> {
                _uiState.update { it.copy(packageName = action.packageName) }
                prefs.edit().putString("protection_last_pkg", action.packageName).apply()
                scheduleConfigSync()
            }
            is ProtectViewAction.ToggleFullProtection -> setFullProtection(action.enabled)
            is ProtectViewAction.ToggleProtection -> toggleProtection()
            is ProtectViewAction.EnableKeepAlive -> enableKeepAlive()
            is ProtectViewAction.DisableKeepAlive -> disableKeepAlive()
            is ProtectViewAction.AddToWhitelist -> _events.tryEmit(ProtectEvent.AddToWhitelist)
            is ProtectViewAction.RemoveFromWhitelist -> removeFromWhitelist(action.packageName)
            is ProtectViewAction.ExportWhitelist -> exportWhitelist(action.text)
            is ProtectViewAction.ImportWhitelist -> importWhitelist(action.text)
            is ProtectViewAction.CopyQQGroup -> _events.tryEmit(ProtectEvent.CopyQQGroup)
            is ProtectViewAction.JoinQQGroup -> _events.tryEmit(ProtectEvent.JoinQQGroup)
            is ProtectViewAction.DismissResult -> {
                _uiState.update { it.copy(showFullProtectionResult = false) }
            }
            is ProtectViewAction.SetAuthMode -> setAuthMode(action.mode)
        }
    }

    // ==================== serviceConnected 轮询 ====================
    private fun startServiceConnectedPolling() {
        viewModelScope.launch {
            while (true) {
                val connected = runCatching { Stellar.pingBinder() }.getOrDefault(false)
                val auth = if (connected) {
                    runCatching {
                        when (Stellar.uid) {
                            0 -> "Root"
                            2000 -> "ADB"
                            else -> "UID " + Stellar.uid
                        }
                    }.getOrDefault("Connected")
                } else "None"
                _uiState.update {
                    if (it.serviceConnected != connected || it.authMode != auth) {
                        it.copy(serviceConnected = connected, authMode = auth)
                    } else it
                }
                delay(2000)
            }
        }
    }

    // ==================== 配置同步 ====================
    private fun scheduleConfigSync() {
        val ctx = MyApplication.instance ?: return
        configSyncJob?.cancel()
        configSyncJob = viewModelScope.launch {
            delay(500)
            withContext(Dispatchers.IO) {
                KeepAliveManager.syncConfigToDaemon(ctx, KeepAliveManager.Scope.PROTECT)
            }
        }
    }

    private fun loadPersistedState() {
        val savedPkg = prefs.getString("protection_last_pkg", "") ?: ""
        val savedFull = prefs.getBoolean("full_protection", false)
        _uiState.update {
            it.copy(
                packageName = savedPkg,
                isFullProtection = savedFull,
                protectMode = if (savedFull) "全面防护" else "普通拦截"
            )
        }
        AppLogger.i("Protect", "恢复持久化状态: pkg=$savedPkg, full=$savedFull")
    }

    fun reconcileProtectionState(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastReconcileTime < 1500) {
            AppLogger.i("Protect", "reconcile 太频繁，跳过")
            return
        }
        lastReconcileTime = now

        if (isReconciling) {
            AppLogger.i("Protect", "已在恢复中，跳过")
            return
        }

        val wantActive = prefs.getBoolean("protection_intent_active", false)
        val service = MyAccessibilityService.getInstance()
        val reallyRunning = service?.isProtectionActive ?: false

        AppLogger.i("Protect", "reconcile: wantActive=$wantActive, reallyRunning=$reallyRunning")

        when {
            wantActive && reallyRunning -> {
                _uiState.update { it.copy(isProtectionActive = true) }
            }
            wantActive && !reallyRunning -> {
                AppLogger.i("Protect", "意图开但防护未跑，自动恢复")
                isReconciling = true
                viewModelScope.launch {
                    try {
                        autoStartProtection()
                    } finally {
                        isReconciling = false
                    }
                }
            }
            else -> {
                _uiState.update { it.copy(isProtectionActive = false) }
            }
        }
    }

    private suspend fun autoStartProtection() {
        val context = MyApplication.instance ?: return

        val isFull = prefs.getBoolean("full_protection", false)
        val pkg = (prefs.getString("protection_last_pkg", "") ?: "").trim()

        AppLogger.i("Protect", "autoStart: isFull=$isFull, pkg=$pkg")

        if (!isFull && pkg.isEmpty()) {
            AppLogger.w("Protect", "自动恢复失败：普通模式但没有包名")
            return
        }

        try {
            val a11yOk = ensureAccessibility(context)
            if (!a11yOk) {
                AppLogger.e("Protect", "无障碍最终未开启，放弃自动恢复")
                return
            }

            val service = MyAccessibilityService.getInstance()
            service?.setFullProtection(isFull)

            withContext(Dispatchers.IO) {
                val soundKeyListener = MainActivity.getInstance()?.getSoundKeyListener()
                if (isFull) {
                    soundKeyListener?.startFullProtection()
                } else {
                    soundKeyListener?.setFullProtection(false)
                    soundKeyListener?.startListening(pkg)
                }
            }

            _uiState.update {
                it.copy(
                    isProtectionActive = true,
                    isFullProtection = isFull,
                    protectMode = if (isFull) "全面防护" else "普通拦截"
                )
            }
            AppLogger.i("Protect", "★ 自动恢复防护成功 (模式=${if (isFull) "全面" else "普通"}, pkg=$pkg)")
        } catch (e: Exception) {
            AppLogger.e("Protect", "自动恢复防护异常: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private suspend fun ensureAccessibility(context: Context): Boolean {
        if (MyAccessibilityService.getInstance() != null) {
            AppLogger.i("Protect", "无障碍实例已存在，无需开启")
            return true
        }

        val helper = AccessibilityHelper(context)

        val systemEnabled = withContext(Dispatchers.IO) {
            runCatching { helper.isAccessibilityServiceEnabled() }.getOrDefault(false)
        }
        AppLogger.i("Protect", "系统无障碍设置: enabled=$systemEnabled")

        val maxAttempts = 30
        for (attempt in 1..maxAttempts) {
            AppLogger.i("Protect", "无障碍开启尝试 $attempt/$maxAttempts")

            val err = runCatching {
                withContext(Dispatchers.IO) {
                    helper.enableAccessibilitySmart()
                }
            }.exceptionOrNull()
            if (err != null) {
                AppLogger.w("Protect", "  enableAccessibilitySmart 异常: ${err.message}")
            }

            delay(500)

            if (MyAccessibilityService.getInstance() != null) {
                AppLogger.i("Protect", "✓ 无障碍已开启（第 $attempt 次尝试）")
                return true
            }
        }

        AppLogger.e("Protect", "✗ 无障碍 $maxAttempts 次尝试后仍未开启")
        return false
    }

    private fun enableKeepAlive() {
        val context = MyApplication.instance ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val ok = KeepAliveManager.enable(context, KeepAliveManager.Scope.PROTECT)
            withContext(Dispatchers.Main) {
                if (ok) {
                    prefs.edit()
                        .putBoolean("protection_intent_active", true)
                        .putString("protection_last_pkg", _uiState.value.packageName)
                        .putBoolean("full_protection", _uiState.value.isFullProtection)
                        .apply()

                    _uiState.update { it.copy(keepAliveEnabled = true) }
                    _events.tryEmit(ProtectEvent.ShowToast("极强保活已开启", ToastType.Success))
                    AppLogger.i("Protect", "极强保活已开启，意图已记录")
                } else {
                    _events.tryEmit(ProtectEvent.ShowToast("极强保活开启失败，请检查 Stellar", ToastType.Error))
                    AppLogger.e("Protect", "极强保活开启失败")
                }
            }
        }
    }

    private fun disableKeepAlive() {
        val context = MyApplication.instance ?: return
        viewModelScope.launch(Dispatchers.IO) {
            KeepAliveManager.disable(context, KeepAliveManager.Scope.PROTECT)
            withContext(Dispatchers.Main) {
                prefs.edit().putBoolean("protection_intent_active", false).apply()
                _uiState.update { it.copy(keepAliveEnabled = false) }
                _events.tryEmit(ProtectEvent.ShowToast("极强保活已关闭"))
                AppLogger.i("Protect", "极强保活已关闭，意图已清除")
            }
        }
    }

    private fun startStatusPolling() {
        viewModelScope.launch {
            while (true) {
                val ctx = MyApplication.instance
                if (ctx != null) {
                    val realKeepAlive = KeepAliveManager.isEnabled(
                        ctx, KeepAliveManager.Scope.PROTECT
                    )
                    if (_uiState.value.keepAliveEnabled != realKeepAlive) {
                        _uiState.update { it.copy(keepAliveEnabled = realKeepAlive) }
                    }
                }
                syncProtectionState()
                delay(1000)
            }
        }
    }

    private fun syncProtectionState() {
        val service = MyAccessibilityService.getInstance() ?: return

        val realActive = service.isProtectionActive
        val realFull = service.isFullProtection
        val uiFull = _uiState.value.isFullProtection

        if (uiFull && !realFull) {
            service.setFullProtection(true)
            AppLogger.i("Protect", "把 UI full=true 推给 service")
            return
        }

        if (_uiState.value.isProtectionActive != realActive) {
            AppLogger.w(
                "Protect",
                "防护状态漂移: UI=${_uiState.value.isProtectionActive}, real=$realActive，以 real 为准"
            )
            _uiState.update { it.copy(isProtectionActive = realActive) }
        }
    }

    private fun refreshAuthStatus() {
        val ctx = MyApplication.instance
        val authMode = if (ctx != null) {
            AuthModeManager.resolve(ctx)
        } else "None"

        val service = MyAccessibilityService.getInstance()
        val isActive = service?.isProtectionActive ?: false

        _uiState.update {
            it.copy(
                authMode = authMode,
                isProtectionActive = isActive
            )
        }
    }

    private fun setAuthMode(mode: String) {
        val context = MyApplication.instance ?: return
        AuthModeManager.setPreferred(context, mode)
        _uiState.update { it.copy(preferredAuthMode = mode) }

        AppLogger.i("Protect", "切换拦截模式: $mode")

        if (_uiState.value.isProtectionActive) {
            AppLogger.i("Protect", "防护开着，重启以应用新模式")
            viewModelScope.launch {
                val service = MyAccessibilityService.getInstance()
                withContext(Dispatchers.IO) {
                    service?.stopProtection()
                }
                delay(300)
                toggleProtection()
                delay(200)
                refreshAuthStatus()
            }
        } else {
            refreshAuthStatus()
        }
    }

    private fun loadWhitelist() {
        viewModelScope.launch {
            val context = MyApplication.instance ?: return@launch
            val prefs = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)

            val builtinSet = prefs.getStringSet("builtin_whitelist", emptySet()) ?: emptySet()
            val userSet = prefs.getStringSet("user_whitelist", emptySet()) ?: emptySet()

            val allPackages = builtinSet + userSet
            val pm = context.packageManager

            val apps = allPackages.map { pkg ->
                val isBuiltin = builtinSet.contains(pkg)
                val appName = try {
                    val appInfo = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(appInfo).toString()
                } catch (e: Exception) {
                    pkg
                }
                WhitelistApp(
                    packageName = pkg,
                    appName = appName,
                    isBuiltin = isBuiltin
                )
            }.sortedBy { it.appName }

            _uiState.update { it.copy(whitelist = apps) }
        }
    }

    private fun openApp() {
        val pkg = _uiState.value.packageName.trim()
        if (pkg.isEmpty()) {
            _events.tryEmit(ProtectEvent.ShowToast("请输入包名", ToastType.Warning))
            return
        }
        _events.tryEmit(ProtectEvent.OpenApp)
    }

    private fun setFullProtection(enabled: Boolean) {
        if (_uiState.value.isFullProtection == enabled) {
            AppLogger.i("Protect", "setFullProtection 值未变，跳过: $enabled")
            return
        }

        if (_uiState.value.isProtectionActive) {
            _events.tryEmit(ProtectEvent.ShowToast("请先关闭防护再切换模式", ToastType.Warning))
            return
        }

        _uiState.update {
            it.copy(
                isFullProtection = enabled,
                protectMode = if (enabled) "全面防护" else "普通拦截"
            )
        }

        val service = MyAccessibilityService.getInstance()
        service?.setFullProtection(enabled)

        prefs.edit().putBoolean("full_protection", enabled).apply()
        AppLogger.i("Protect", "setFullProtection: $enabled")
        scheduleConfigSync()
    }

    // ==================== 开启/关闭防护 ====================
    private fun toggleProtection() {
        val context = MyApplication.instance ?: return
        val service = MyAccessibilityService.getInstance()

        // ========== 关闭防护 ==========
        if (_uiState.value.isProtectionActive) {
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    service?.stopProtection()
                    val soundKeyListener = MainActivity.getInstance()?.getSoundKeyListener()
                    soundKeyListener?.stopListening()
                }

                prefs.edit().putBoolean("protection_intent_active", false).apply()
                if (KeepAliveManager.isEnabled(context, KeepAliveManager.Scope.PROTECT)) {
                    withContext(Dispatchers.IO) {
                        KeepAliveManager.disable(context, KeepAliveManager.Scope.PROTECT)
                    }
                    _uiState.update { it.copy(keepAliveEnabled = false) }
                }

                _uiState.update { it.copy(isProtectionActive = false) }
                refreshAuthStatus()
                _events.tryEmit(ProtectEvent.ShowToast("防护已关闭", ToastType.Error))
            }
            return
        }

        // ========== 开启防护 ==========
        val pkg = _uiState.value.packageName.trim()
        if (!_uiState.value.isFullProtection && pkg.isEmpty()) {
            _events.tryEmit(ProtectEvent.ShowToast("请输入应用包名", ToastType.Warning))
            return
        }

        val mode = _uiState.value.preferredAuthMode
        _uiState.update { it.copy(isStartingProtection = true, isEnablingAccessibility = true) }

        viewModelScope.launch {
            try {
                val hasPermission = withContext(Dispatchers.IO) {
                    when (mode) {
                        AuthModeManager.MODE_ROOT -> AuthModeManager.isRootAvailable()
                        AuthModeManager.MODE_SHIZUKU -> AuthModeManager.isShizukuAvailable()
                        else -> false
                    }
                }

                AppLogger.i("Protect", "开启防护: mode=$mode, hasPermission=$hasPermission")

                if (!hasPermission) {
                    _uiState.update { it.copy(isStartingProtection = false, isEnablingAccessibility = false) }

                    val granted = withContext(Dispatchers.IO) {
                        requestPermissionForMode(context, mode)
                    }

                    if (!granted) {
                        _events.tryEmit(ProtectEvent.ShowToast(
                            when (mode) {
                                AuthModeManager.MODE_ROOT -> "Root 授权失败"
                                AuthModeManager.MODE_SHIZUKU -> "Stellar 授权失败"
                                else -> "未选择拦截模式"
                            },
                            ToastType.Error
                        ))
                        return@launch
                    }

                    AppLogger.i("Protect", "权限申请成功: $mode")
                    _uiState.update { it.copy(isStartingProtection = true, isEnablingAccessibility = true) }
                }

                val a11yOk = ensureAccessibility(context)
                _uiState.update { it.copy(isEnablingAccessibility = false) }

                if (!a11yOk) {
                    _uiState.update { it.copy(isStartingProtection = false) }
                    _events.tryEmit(ProtectEvent.ShowAccessibilityFailed("无障碍无法自动开启"))
                    _events.tryEmit(ProtectEvent.ShowToast("无障碍未开启，无法启动防护", ToastType.Error))
                    return@launch
                }

                withContext(Dispatchers.IO) {
                    val soundKeyListener = MainActivity.getInstance()?.getSoundKeyListener()
                    if (_uiState.value.isFullProtection) {
                        soundKeyListener?.startFullProtection()
                    } else {
                        soundKeyListener?.setFullProtection(false)
                        soundKeyListener?.startListening(pkg)
                    }
                }

                prefs.edit()
                    .putBoolean("protection_intent_active", true)
                    .putString("protection_last_pkg", pkg)
                    .putBoolean("full_protection", _uiState.value.isFullProtection)
                    .apply()

                _uiState.update {
                    it.copy(
                        isStartingProtection = false,
                        isEnablingAccessibility = false,
                        isProtectionActive = true
                    )
                }

                refreshAuthStatus()
                AppLogger.i("Protect", "防护已启动 (模式=${_uiState.value.protectMode}, 包名=$pkg)")
                _events.tryEmit(ProtectEvent.ShowProtectionResult(true, "防护已启动"))

            } catch (e: Exception) {
                AppLogger.e("Protect", "启动防护异常: ${e.message}")
                _uiState.update {
                    it.copy(
                        isStartingProtection = false,
                        isEnablingAccessibility = false
                    )
                }
                _events.tryEmit(ProtectEvent.ShowToast("启动失败: ${e.message}", ToastType.Error))
            }
        }
    }

    private suspend fun requestPermissionForMode(context: Context, mode: String): Boolean {
        return when (mode) {
            AuthModeManager.MODE_ROOT -> {
                AppLogger.i("Protect", "申请 Root 权限")
                withContext(Dispatchers.IO) {
                    try {
                        val process = Runtime.getRuntime().exec("su -c exit")
                        process.waitFor()
                    } catch (e: Exception) {
                        AppLogger.e("Protect", "Root 申请异常: ${e.message}")
                    }
                    AuthModeManager.isRootAvailable()
                }
            }

            AuthModeManager.MODE_SHIZUKU -> {
                AppLogger.i("Protect", "申请 Stellar 权限")
                withContext(Dispatchers.IO) {
                    try {
                        if (!Stellar.pingBinder()) {
                            AppLogger.w("Protect", "Stellar 未启动")
                            return@withContext false
                        }
                        if (!Stellar.checkSelfPermission()) {
                            Stellar.requestPermission("stellar", 1001)
                            var i = 0
                            while (i < 60) {
                                delay(500); i++
                                if (Stellar.checkSelfPermission()) {
                                    return@withContext true
                                }
                            }
                            return@withContext false
                        }
                        true
                    } catch (e: Exception) {
                        AppLogger.e("Protect", "Stellar 申请异常: ${e.message}")
                        false
                    }
                }
            }

            else -> false
        }
    }

    private fun removeFromWhitelist(packageName: String) {
        val context = MyApplication.instance ?: return
        val prefs = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)

        val builtinSet = prefs.getStringSet("builtin_whitelist", emptySet()) ?: emptySet()
        if (builtinSet.contains(packageName)) {
            _events.tryEmit(ProtectEvent.ShowToast("内置白名单无法移除", ToastType.Error))
            return
        }

        val userSet = (prefs.getStringSet("user_whitelist", emptySet()) ?: emptySet()).toMutableSet()
        userSet.remove(packageName)
        prefs.edit().putStringSet("user_whitelist", userSet).apply()

        val service = MyAccessibilityService.getInstance()
        service?.removeFromWhitelist(packageName)

        loadWhitelist()
        _events.tryEmit(ProtectEvent.ShowToast("已从白名单移除", ToastType.Success))
        scheduleConfigSync()
    }

    private fun exportWhitelist(text: String) {
        val context = MyApplication.instance ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val clip = android.content.ClipData.newPlainText("whitelist", text)
        clipboard.setPrimaryClip(clip)
        _events.tryEmit(ProtectEvent.ShowToast("已复制到剪贴板", ToastType.Success))
    }

    private fun importWhitelist(text: String) {
        val context = MyApplication.instance ?: return
        val prefs = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
        val builtinSet = prefs.getStringSet("builtin_whitelist", emptySet()) ?: emptySet()
        val userSet = (prefs.getStringSet("user_whitelist", emptySet()) ?: emptySet()).toMutableSet()

        var addedCount = 0

        try {
            val jsonArray = JSONArray(text)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.optJSONObject(i)
                val pkg = obj?.optString("packageName") ?: jsonArray.optString(i)

                if (pkg.isNotEmpty() && !builtinSet.contains(pkg) && userSet.add(pkg)) {
                    addedCount++
                }
            }
        } catch (e: Exception) {
            val lines = text.split("\n", ",")
            for (line in lines) {
                val pkg = line.trim()
                if (pkg.isNotEmpty() && !builtinSet.contains(pkg) && userSet.add(pkg)) {
                    addedCount++
                }
            }
        }

        prefs.edit().putStringSet("user_whitelist", userSet).apply()

        val service = MyAccessibilityService.getInstance()
        service?.setWhitelist(builtinSet + userSet)

        loadWhitelist()
        _events.tryEmit(ProtectEvent.ShowToast("导入成功，新增 $addedCount 个应用", ToastType.Success))
        scheduleConfigSync()
    }

    fun onFullProtectionResult(success: Boolean, count: Int) {
        _uiState.update {
            it.copy(
                showFullProtectionResult = true,
                fullProtectionSuccess = success,
                fullProtectionCount = count
            )
        }
    }
}