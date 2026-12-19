package mio.lock.kill.ui.common.viewmodel.appmanage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import mio.lock.kill.core.app.AppManager
import mio.lock.kill.core.app.AppState
import mio.lock.kill.ui.common.viewmodel.selector.AppInfo
import mio.lock.kill.ui.common.viewmodel.selector.AppSelectorViewModel
import mio.lock.kill.ui.common.viewmodel.selector.SortType

data class LoadingState(
    val loading: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val message: String = ""
)

class AppManageViewModel : ViewModel() {

    val selector = AppSelectorViewModel()

    val searchQuery: StateFlow<String> = selector.searchQuery
    val sortType = selector.sortType
    val isDescending = selector.isDescending
    val selectedApps: StateFlow<Set<String>> = selector.selectedApps
    val iconCache = selector.iconCache
    val isLoading = selector.isLoading

    private val _showSystemApps = MutableStateFlow(false)
    val showSystemApps: StateFlow<Boolean> = _showSystemApps.asStateFlow()

    private val _filter = MutableStateFlow(AppFilter.ALL)
    val filter: StateFlow<AppFilter> = _filter.asStateFlow()

    private val _frozenSet = MutableStateFlow<Set<String>>(emptySet())
    val frozenSet: StateFlow<Set<String>> = _frozenSet.asStateFlow()

    private val _suspendedSet = MutableStateFlow<Set<String>>(emptySet())
    val suspendedSet: StateFlow<Set<String>> = _suspendedSet.asStateFlow()

    private val _hiddenSet = MutableStateFlow<Set<String>>(emptySet())
    val hiddenSet: StateFlow<Set<String>> = _hiddenSet.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _loadingState = MutableStateFlow(LoadingState())
    val loadingState: StateFlow<LoadingState> = _loadingState.asStateFlow()

    private val _filteredApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val filteredApps: StateFlow<List<AppInfo>> = _filteredApps.asStateFlow()

    private var initialLoaded = false

    private val selfPkg: String?
        get() = mio.lock.kill.MyApplication.instance?.packageName

    init {
        val ctx = mio.lock.kill.MyApplication.instance
        if (ctx != null) {
            AppManager.setProtectSelf(
                mio.lock.kill.core.guard.SelfProtectionManager.isEnabled(ctx)
            )
        }

        viewModelScope.launch {
            combine(
                selector.filteredApps,
                _filter,
                _frozenSet,
                _suspendedSet,
                _showSystemApps
            ) { arr ->
                @Suppress("UNCHECKED_CAST")
                val all = arr[0] as List<AppInfo>
                val f = arr[1] as AppFilter
                val frozen = arr[2] as Set<String>
                val suspended = arr[3] as Set<String>
                val showSys = arr[4] as Boolean

                var list = if (showSys) all else all.filter { !it.isSystem }

                list = when (f) {
                    AppFilter.ALL -> list
                    AppFilter.FROZEN -> list.filter { it.packageName in frozen }
                    AppFilter.NOT_FROZEN -> list.filter { it.packageName !in frozen }
                    AppFilter.SUSPENDED -> list.filter { it.packageName in suspended }
                    AppFilter.NOT_SUSPENDED -> list.filter { it.packageName !in suspended }
                }
                list
            }.collect { list ->
                _filteredApps.value = list
            }
        }

        viewModelScope.launch {
            selector.apps.collect { all ->
                if (all.isNotEmpty() && !initialLoaded) {
                    initialLoaded = true
                    val userApps = all.filter { !it.isSystem }.map { it.packageName }
                    if (userApps.isNotEmpty()) refreshPackages(userApps)
                }
            }
        }
    }

    fun setShowSystemApps(show: Boolean) {
        _showSystemApps.value = show
        if (selector.showSystemApps.value != show) {
            selector.toggleShowSystemApps()
        }
        if (show) {
            val sysPkgs = selector.apps.value
                .filter { it.isSystem }
                .map { it.packageName }
            val notQueried = sysPkgs.filter {
                it !in _frozenSet.value && it !in _suspendedSet.value
            }
            if (notQueried.isNotEmpty()) {
                refreshPackages(notQueried)
            }
        }
    }

    fun refreshAll() {
        val showSys = _showSystemApps.value
        val pkgs = selector.apps.value
            .filter { showSys || !it.isSystem }
            .map { it.packageName }
        if (pkgs.isEmpty()) return
        runDetect(pkgs)
    }

    fun refreshPackages(pkgs: List<String>) {
        if (pkgs.isEmpty()) return
        runDetect(pkgs)
    }

    private fun runDetect(pkgs: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            _loadingState.value = LoadingState(
                loading = true, done = 0, total = pkgs.size,
                message = "正在检测应用状态..."
            )
            try {
                val states = AppState.loadAll(pkgs) { done, total ->
                    _loadingState.value = LoadingState(
                        loading = true, done = done, total = total,
                        message = "正在检测 $done / $total"
                    )
                }
                _frozenSet.value = _frozenSet.value - pkgs.toSet() + states.disabled
                _suspendedSet.value = _suspendedSet.value - pkgs.toSet() + states.suspended
                _hiddenSet.value = _hiddenSet.value - pkgs.toSet() + states.hidden
            } finally {
                _loadingState.value = LoadingState(loading = false)
            }
        }
    }

    fun setFilter(f: AppFilter) {
        _filter.value = f
    }

    fun setSearchQuery(q: String) = selector.setSearchQuery(q)
    fun setSortType(t: SortType) = selector.setSortType(t)
    fun toggleOrder() = selector.toggleOrder()
    fun toggleSelection(pkg: String) = selector.toggleSelection(pkg)
    fun clearSelection() = selector.clearSelection()

    fun selectAllVisible() {
        val visible = _filteredApps.value.map { it.packageName }
        if (visible.isEmpty()) return
        selector.clearSelection()
        visible.forEach { selector.toggleSelection(it) }
    }

    fun deselectVisible() {
        val visible = _filteredApps.value.map { it.packageName }.toSet()
        val remaining = selectedApps.value - visible
        selector.clearSelection()
        remaining.forEach { selector.toggleSelection(it) }
    }

    fun batchFreeze(pkgs: List<String>) = batch(pkgs) { it.forEach { p -> AppManager.freeze(p) } }
    fun batchUnfreeze(pkgs: List<String>) = batch(pkgs) { it.forEach { p -> AppManager.unfreeze(p) } }
    fun batchSuspend(pkgs: List<String>) = batch(pkgs) { it.forEach { p -> AppManager.suspend(p) } }
    fun batchUnsuspend(pkgs: List<String>) = batch(pkgs) { it.forEach { p -> AppManager.unsuspend(p) } }
    fun batchHide(pkgs: List<String>) = batch(pkgs) { it.forEach { p -> AppManager.hide(p) } }
    fun batchUnhide(pkgs: List<String>) = batch(pkgs) { it.forEach { p -> AppManager.unhide(p) } }
    fun batchUninstall(pkgs: List<String>) = batch(pkgs) { it.forEach { p -> AppManager.uninstall(p) } }
    fun batchForceUninstall(pkgs: List<String>) = batch(pkgs) { it.forEach { p -> AppManager.forceUninstall(p) } }
    fun batchRestoreNormal(pkgs: List<String>) = batch(pkgs) { it.forEach { p -> AppManager.restoreNormal(p) } }

    private fun batch(pkgs: List<String>, block: (List<String>) -> Unit) {
        if (pkgs.isEmpty()) return

        val self = selfPkg
        val safePkgs = if (self == null) pkgs else pkgs.filter { it != self }
        if (safePkgs.isEmpty()) return

        _busy.value = true
        _loadingState.value = LoadingState(
            loading = true, total = safePkgs.size,
            message = "正在执行操作..."
        )
        viewModelScope.launch(Dispatchers.IO) {
            try {
                block(safePkgs)
            } finally {
                _busy.value = false
                val states = AppState.loadAll(safePkgs) { done, total ->
                    _loadingState.value = LoadingState(
                        loading = true, done = done, total = total,
                        message = "正在刷新 $done / $total"
                    )
                }
                _frozenSet.value = _frozenSet.value - safePkgs.toSet() + states.disabled
                _suspendedSet.value = _suspendedSet.value - safePkgs.toSet() + states.suspended
                _hiddenSet.value = _hiddenSet.value - safePkgs.toSet() + states.hidden
                _loadingState.value = LoadingState(loading = false)
                selector.clearSelection()
            }
        }
    }
}
