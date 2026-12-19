package mio.lock.kill.ui.common.viewmodel.kpm

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 页面初始化阶段 */
enum class InitStep { CHECK_ROOT, DISCLAIMER, READY }

/** 安装向导阶段 */
enum class SetupStage { IDLE, DETECTING, CONFIRM, INSTALLING, DONE, MANUAL_REQUIRED, FAILED }

data class CustomDirEntry(
    val path: String,
    /** 是否为自动补充的另一侧路径（FUSE ↔ /data/media/0） */
    val mirrored: Boolean = false
)

data class KpmUiState(
    val step: InitStep = InitStep.CHECK_ROOT,
    val isChecking: Boolean = true,
    val hasRoot: Boolean = false,

    val loading: Boolean = false,
    val isLoaded: Boolean = false,
    val protectionOn: Boolean = false,
    val blockedCount: Long = 0L,
    val degraded: Boolean = false,
    val statusText: String = "",

    /** 模块目录保护 */
    val moduleProtectOn: Boolean = false,
    val moduleBlockCount: Long = 0L,

    /** 版本对比 */
    val versionRaw: String = "",
    val version: KpmVersions.CompareResult =
        KpmVersions.CompareResult(KpmVersions.VStatus.UNKNOWN),

    /** hook 失败明细（已过滤可忽略项） */
    val hookFailures: List<KpmRepository.HookFailure> = emptyList(),
    val hookRaw: String = "",

    /** 告警：最近一次尝试写模块目录的进程名 */
    val alertComm: String? = null,

    /** 自定义目录防护 */
    val customDirEnabled: Boolean = false,
    val customDirs: List<CustomDirEntry> = emptyList(),

    /** 拦截行为掩码 */
    val mask: Int = KpmDirs.Op.DEFAULT_MASK,

    /** 拦截记录 */
    val records: List<KpmRepository.Record> = emptyList(),
    val recordCapacity: Int = KpmVersions.DEFAULT_RECORD_CAPACITY,

    /** 开机自启 */
    val autoStartEnabled: Boolean = false,

    /** 安装向导 */
    val showSetupDialog: Boolean = false,
    val setupStage: SetupStage = SetupStage.IDLE,
    val kPatchInstalled: Boolean = false,
    val kPatchModuleInstalled: Boolean = false,
    val managers: List<KpmDirs.Manager> = emptyList(),
    val consoleLines: List<String> = emptyList(),
    val setupMessage: String = "",

    /** 弹窗开关 */
    val showVersionDialog: Boolean = false,
    val showHooksDialog: Boolean = false,
    val showProtectedDirsDialog: Boolean = false,
    val showCustomDirDialog: Boolean = false,
    val showMaskDialog: Boolean = false,
    val showRecordsDialog: Boolean = false,
    val showCapacityDialog: Boolean = false,
    val showAutoStartWarning: Boolean = false,
    val showManagerDialog: Boolean = false,
    val showPowerMenu: Boolean = false,

    /** 一键卸载确认与过程 */
    val showUnloadConfirm: Boolean = false,
    val unloadRunning: Boolean = false,
    val showUnloadConsole: Boolean = false,
    val unloadLines: List<String> = emptyList(),
    val unloadResult: String = "",

    /** 危险路径拦截提示 */
    val showDangerPathDialog: Boolean = false,
    val dangerPathMessage: String = "",

    val toast: String? = null
)

class KpmViewModel : ViewModel() {

    private val _state = MutableStateFlow(KpmUiState())
    val state: StateFlow<KpmUiState> = _state.asStateFlow()

    private var appContext: Context? = null

    /** 安装/加载过程中的实时输出 */
    private val consoleSink = KpmRepository.LineSink { line ->
        _state.update { it.copy(consoleLines = (it.consoleLines + line).takeLast(400)) }
    }

    // ------------------------------------------------------------ 初始化

    /** 绑定 Context 并从本地恢复规则列表（内核 D:Q 可能不可用） */
    fun bindContext(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_CUSTOM_DIRS, "").orEmpty()
        if (saved.isNotBlank()) {
            val restored = saved.lineSequence()
                .filter { it.startsWith("/") }
                .map { CustomDirEntry(it) }
                .toList()
            _state.update { it.copy(customDirs = restored) }
        }
        val cap = prefs.getInt(KEY_RECORD_CAP, KpmVersions.DEFAULT_RECORD_CAPACITY)
        _state.update { it.copy(recordCapacity = cap) }
    }

    fun initCheck(context: Context) = viewModelScope.launch {
        _state.update { it.copy(isChecking = true, step = InitStep.CHECK_ROOT) }
        if (!KpmRepository.checkRoot()) {
            _state.update { it.copy(isChecking = false, hasRoot = false) }
            return@launch
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val agreed = prefs.getBoolean(KEY_DISCLAIMER, false)
        if (agreed) {
            _state.update { it.copy(isChecking = false, hasRoot = true, step = InitStep.READY) }
            refresh()
        } else {
            _state.update { it.copy(isChecking = false, hasRoot = true, step = InitStep.DISCLAIMER) }
        }
    }

    fun passDisclaimer(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DISCLAIMER, true).apply()
        _state.update { it.copy(step = InitStep.READY) }
        refresh()
    }

    // ------------------------------------------------------------ 刷新

    fun refresh() = viewModelScope.launch {
        _state.update { it.copy(loading = true) }

        val status = KpmRepository.parseStatus(KpmRepository.queryStatus().out)
        val versionRaw = KpmRepository.queryVersion().out
        val hooksRaw = KpmRepository.queryHookFails().out
        val moduleStatus = KpmRepository.parseModuleStatus(KpmRepository.queryModuleProtect().out)
        val alert = KpmRepository.parseAlert(KpmRepository.queryAlert().out)
        val maskRaw = KpmRepository.queryMask().out
        val dirsRaw = KpmRepository.queryCustomDirs().out
        val autoStart = KpmRepository.checkAutoStart()

        val version = KpmVersions.evaluate(versionRaw)
        val hookFailures = KpmRepository.parseHookFailures(hooksRaw).filterNot { it.ignorable }
        val mask = KpmDirs.parseMask(maskRaw) ?: KpmDirs.Op.DEFAULT_MASK
        val remoteDirs = KpmRepository.parseCustomDirs(dirsRaw)

        _state.update { prev ->
            // 内核能回读就以内核为准，否则保留本地记录
            val dirs = if (remoteDirs.isNotEmpty()) {
                remoteDirs.map { CustomDirEntry(it) }
            } else {
                prev.customDirs
            }
            prev.copy(
                loading = false,
                isLoaded = status.loaded,
                protectionOn = status.protectionOn,
                blockedCount = status.blockedCount,
                degraded = status.degraded,
                statusText = status.raw,
                versionRaw = versionRaw.trim(),
                version = version,
                hookRaw = hooksRaw.trim(),
                hookFailures = hookFailures,
                moduleProtectOn = moduleStatus.enabled,
                moduleBlockCount = moduleStatus.blockedCount,
                alertComm = alert,
                mask = mask,
                customDirs = dirs,
                customDirEnabled = if (remoteDirs.isNotEmpty()) {
                    KpmRepository.parseCustomDirEnabled(dirsRaw)
                } else {
                    prev.customDirEnabled
                },
                autoStartEnabled = autoStart
            )
        }
        persistCustomDirs()
    }

    // ------------------------------------------------------------ 主防护

    fun toggleProtection(on: Boolean) = viewModelScope.launch {
        val r = if (on) KpmRepository.enableProtection() else KpmRepository.disableProtection()
        _state.update {
            it.copy(
                toast = when {
                    !r.ok -> "操作失败：${r.out}"
                    on -> "已开启防护（5 秒排水期后生效）"
                    else -> "已关闭防护"
                }
            )
        }
        // 排水期内状态不会立刻变化，稍等再读一次
        if (on) delay(1200)
        refresh()
    }

    fun unlock() = viewModelScope.launch {
        val r = KpmRepository.unlock()
        _state.update {
            it.copy(toast = if (r.ok) "已解锁，10 秒内可安全卸载模块" else "解锁失败：${r.out}")
        }
    }


    // ------------------------------------------------------------ 一键卸载

    fun requestUnload() = _state.update { it.copy(showUnloadConfirm = true) }

    fun dismissUnload() = _state.update {
        it.copy(showUnloadConfirm = false, unloadResult = "")
    }

    fun closeUnloadConsole() = _state.update {
        it.copy(showUnloadConsole = false, unloadResult = "")
    }

    fun unloadNow() = viewModelScope.launch {
        _state.update {
            it.copy(
                showUnloadConfirm = false,
                showUnloadConsole = true,
                unloadRunning = true,
                unloadLines = emptyList(),
                unloadResult = ""
            )
        }
        val sink = KpmRepository.LineSink { line ->
            _state.update { it.copy(unloadLines = (it.unloadLines + line).takeLast(200)) }
        }
        val r = KpmRepository.unloadNow(sink)
        _state.update {
            it.copy(
                unloadRunning = false,
                unloadResult = if (r.ok) "模块已卸载" else r.out
            )
        }
        refresh()
    }
    // ------------------------------------------------------------ 模块目录保护

    fun toggleModuleProtect(on: Boolean) = viewModelScope.launch {
        val r = if (on) KpmRepository.enableModuleProtect() else KpmRepository.disableModuleProtect()
        _state.update {
            it.copy(toast = if (r.ok) "模块目录保护已${if (on) "开启" else "关闭"}" else "失败：${r.out}")
        }
        refresh()
    }

    fun clearAlert() = viewModelScope.launch {
        KpmRepository.clearAlert()
        _state.update { it.copy(alertComm = null, toast = "告警已清除") }
    }

    // ------------------------------------------------------------ 自定义目录

    fun toggleCustomDir(on: Boolean) = viewModelScope.launch {
        val r = if (on) KpmRepository.enableCustomDir() else KpmRepository.disableCustomDir()
        _state.update {
            it.copy(
                customDirEnabled = r.ok && on,
                toast = if (r.ok) "自定义目录防护已${if (on) "开启" else "关闭"}" else "失败：${r.out}"
            )
        }
        refresh()
    }

    /**
     * 添加保护目录。
     *
     * 校验在 App 侧先做一遍：内核虽然也会拒，但只会返回一个 `err`，
     * 用户不知道原因。这里命中危险路径时弹出具体说明，且不会下发到内核。
     */
    fun addCustomDir(rawPath: String) = viewModelScope.launch {
        val existing = _state.value.customDirs.map { it.path }
        val result = KpmDirs.validate(rawPath, existing)
        when (result.check) {
            KpmDirs.PathCheck.OK -> {
                val primary = result.message
                val addResult = KpmRepository.addCustomDir(primary)
                if (!addResult.ok) {
                    _state.update { it.copy(toast = "添加失败：${addResult.out}") }
                    return@launch
                }
                val added = mutableListOf(CustomDirEntry(primary))
                KpmRepository.log("添加保护目录 $primary")

                // 自动补另一侧路径，防止应用用物理路径绕过
                val mirrored = KpmDirs.toPhysicalPath(primary)
                if (mirrored != null && mirrored !in existing) {
                    val r2 = KpmRepository.addCustomDir(mirrored)
                    if (r2.ok) {
                        added += CustomDirEntry(mirrored, mirrored = true)
                        KpmRepository.log("自动补充等价路径 $mirrored")
                    }
                }
                _state.update {
                    it.copy(
                        customDirs = it.customDirs + added,
                        showCustomDirDialog = false,
                        toast = if (added.size > 1) {
                            "已添加 $primary（并自动补充等价路径）"
                        } else {
                            "已添加 $primary"
                        }
                    )
                }
                persistCustomDirs()
                refresh()
            }
            KpmDirs.PathCheck.DANGEROUS -> _state.update {
                it.copy(showDangerPathDialog = true, dangerPathMessage = result.message)
            }
            else -> _state.update { it.copy(toast = result.message) }
        }
    }

    fun removeCustomDir(path: String) = viewModelScope.launch {
        val r = KpmRepository.delCustomDir(path)
        if (r.ok) {
            _state.update {
                it.copy(
                    customDirs = it.customDirs.filterNot { d -> d.path == path },
                    toast = "已删除 $path"
                )
            }
            persistCustomDirs()
            refresh()
        } else {
            _state.update { it.copy(toast = "删除失败：${r.out}") }
        }
    }

    private fun persistCustomDirs() {
        val ctx = appContext ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_CUSTOM_DIRS, _state.value.customDirs.joinToString("\n") { it.path })
            .apply()
    }

    // ------------------------------------------------------------ 掩码

    fun toggleMaskBit(op: KpmDirs.Op, enabled: Boolean) = viewModelScope.launch {
        val current = _state.value.mask
        val next = if (enabled) current or op.bit else current and op.bit.inv()
        applyMask(next)
    }

    fun maskAll() = viewModelScope.launch { applyMask(KpmDirs.Op.ALL_MASK) }
    fun maskDefault() = viewModelScope.launch { applyMask(KpmDirs.Op.DEFAULT_MASK) }
    fun maskNone() = viewModelScope.launch { applyMask(KpmDirs.Op.NONE_MASK) }

    private suspend fun applyMask(mask: Int) {
        val r = KpmRepository.setMask(mask)
        _state.update {
            it.copy(
                mask = if (r.ok) mask else it.mask,
                toast = if (r.ok) "拦截项已设为 0x${KpmDirs.formatMask(mask)}" else "失败：${r.out}"
            )
        }
        refresh()
    }

    // ------------------------------------------------------------ 拦截记录

    fun openRecordsDialog() = viewModelScope.launch {
        val r = KpmRepository.queryRecords()
        _state.update {
            it.copy(records = KpmRepository.parseRecords(r.out), showRecordsDialog = true)
        }
    }

    fun clearRecords() = viewModelScope.launch {
        val r = KpmRepository.clearRecords()
        _state.update {
            it.copy(
                records = if (r.ok) emptyList() else it.records,
                toast = if (r.ok) "拦截记录已清空" else "失败：${r.out}"
            )
        }
        refresh()
    }

    fun setRecordCapacity(n: Int) = viewModelScope.launch {
        val clamped = n.coerceIn(KpmVersions.MIN_RECORD_CAPACITY, KpmVersions.MAX_RECORD_CAPACITY)
        val r = KpmRepository.setRecordCapacity(clamped)
        if (r.ok) {
            appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()
                ?.putInt(KEY_RECORD_CAP, clamped)?.apply()
        }
        _state.update {
            it.copy(
                recordCapacity = if (r.ok) clamped else it.recordCapacity,
                showCapacityDialog = false,
                toast = if (r.ok) "记录容量已设为 $clamped 条（旧记录已清空）" else "失败：${r.out}"
            )
        }
        refresh()
    }

    // ------------------------------------------------------------ 开机自启

    /** 开启前先弹风险说明，用户确认后才真正写入 service.d 脚本 */
    fun requestAutoStart(enable: Boolean) {
        if (enable && !_state.value.autoStartEnabled) {
            _state.update { it.copy(showAutoStartWarning = true) }
        } else {
            applyAutoStart(false)
        }
    }

    fun confirmAutoStart() {
        _state.update { it.copy(showAutoStartWarning = false) }
        applyAutoStart(true)
    }

    private fun applyAutoStart(enable: Boolean) = viewModelScope.launch {
        val r = KpmRepository.setAutoStart(enable)
        _state.update {
            it.copy(
                autoStartEnabled = r.ok && enable,
                toast = when {
                    !r.ok -> "设置失败：${r.out}"
                    enable -> "已开启开机自启"
                    else -> "已关闭开机自启"
                }
            )
        }
    }

    // ------------------------------------------------------------ 安装向导

    fun openSetupDialog() = viewModelScope.launch {
        _state.update {
            it.copy(
                showSetupDialog = true,
                setupStage = SetupStage.DETECTING,
                consoleLines = emptyList(),
                setupMessage = ""
            )
        }
        val installed = KpmRepository.checkKPatchInstalled()
        val moduleInstalled = KpmRepository.checkKPatchModuleInstalled()
        val managers = KpmRepository.detectManagers()
        _state.update {
            it.copy(
                setupStage = SetupStage.CONFIRM,
                kPatchInstalled = installed,
                kPatchModuleInstalled = moduleInstalled,
                managers = managers
            )
        }
    }

    /** 安装 KPatch-Next（如需）+ 加载 MioKPM，控制台实时滚动输出 */
    fun installAndLoad(context: Context) = viewModelScope.launch {
        _state.update {
            it.copy(setupStage = SetupStage.INSTALLING, consoleLines = emptyList(), setupMessage = "")
        }
        consoleSink.onLine("▶ 开始")

        if (!KpmRepository.checkKPatchInstalled()) {
            consoleSink.onLine("▶ 未检测到可用的 KPatch-Next，开始安装")
            val managers = _state.value.managers.ifEmpty { KpmRepository.detectManagers() }
            val install = KpmRepository.installKPatchModule(context, managers, consoleSink)
            if (!install.ok) {
                _state.update {
                    it.copy(
                        setupStage = SetupStage.MANUAL_REQUIRED,
                        setupMessage = install.out,
                        consoleLines = it.consoleLines + "▶ 安装未完成，需要手动处理",
                        kPatchInstalled = KpmRepository.checkKPatchInstalled()
                    )
                }
                return@launch
            }
            consoleSink.onLine("▶ 安装完成，等待模块目录生成")
            delay(1200)
        } else {
            consoleSink.onLine("▶ 已检测到 KPatch-Next，跳过安装")
        }

        if (!KpmRepository.checkKPatchInstalled()) {
            _state.update {
                it.copy(
                    setupStage = SetupStage.MANUAL_REQUIRED,
                    setupMessage = "KPatch-Next 已安装，但 $KPATCH_BIN 仍不可用。\n\n请重启设备后再回来点「一键加载」——模块需要重启才能完成挂载。",
                    kPatchInstalled = false
                )
            }
            return@launch
        }

        consoleSink.onLine("▶ 开始加载 MioKPM")
        val load = KpmRepository.loadBuiltinModule(context, consoleSink)
        _state.update {
            it.copy(
                setupStage = if (load.ok) SetupStage.DONE else SetupStage.FAILED,
                setupMessage = if (load.ok) "MioKPM 已加载，防护功能可用" else load.out,
                kPatchInstalled = true
            )
        }
        if (load.ok) delay(600)
        refresh()
    }

    // ------------------------------------------------------------ 电源

    fun execPower(action: String) = viewModelScope.launch {
        val r = KpmRepository.execPowerAction(action)
        if (!r.ok) _state.update { it.copy(toast = "执行失败：${r.out}") }
    }

    // ------------------------------------------------------------ 弹窗开关

    fun openVersionDialog() = _state.update { it.copy(showVersionDialog = true) }
    fun closeVersionDialog() = _state.update { it.copy(showVersionDialog = false) }

    fun openHooksDialog() = _state.update { it.copy(showHooksDialog = true) }
    fun closeHooksDialog() = _state.update { it.copy(showHooksDialog = false) }

    fun openProtectedDirsDialog() = _state.update { it.copy(showProtectedDirsDialog = true) }
    fun closeProtectedDirsDialog() = _state.update { it.copy(showProtectedDirsDialog = false) }

    fun openCustomDirDialog() = _state.update { it.copy(showCustomDirDialog = true) }
    fun closeCustomDirDialog() = _state.update { it.copy(showCustomDirDialog = false) }

    fun openMaskDialog() = _state.update { it.copy(showMaskDialog = true) }
    fun closeMaskDialog() = _state.update { it.copy(showMaskDialog = false) }

    fun openCapacityDialog() = _state.update { it.copy(showCapacityDialog = true) }
    fun closeCapacityDialog() = _state.update { it.copy(showCapacityDialog = false) }

    fun closeRecordsDialog() = _state.update { it.copy(showRecordsDialog = false) }

    fun openManagerDialog() = _state.update { it.copy(showManagerDialog = true) }
    fun closeManagerDialog() = _state.update { it.copy(showManagerDialog = false) }

    fun dismissDangerPathDialog() = _state.update { it.copy(showDangerPathDialog = false) }

    fun dismissAutoStartWarning() = _state.update { it.copy(showAutoStartWarning = false) }

    fun closeSetupDialog() = _state.update { it.copy(showSetupDialog = false) }

    fun openPowerMenu() = _state.update { it.copy(showPowerMenu = true) }
    fun closePowerMenu() = _state.update { it.copy(showPowerMenu = false) }

    fun consumeToast() = _state.update { it.copy(toast = null) }

    companion object {
        private const val PREFS = "kpm_prefs"
        private const val KEY_DISCLAIMER = "disclaimer_agreed"
        private const val KEY_CUSTOM_DIRS = "custom_dirs"
        private const val KEY_RECORD_CAP = "record_capacity"
        private const val KPATCH_BIN = "/data/adb/modules/KPatch-Next/bin/kpatch"
    }
}
