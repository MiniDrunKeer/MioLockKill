package mio.lock.kill.ui.common.viewmodel.selector

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mio.lock.kill.MyApplication

class AppSelectorViewModel : ViewModel() {

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _filteredApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val filteredApps: StateFlow<List<AppInfo>> = _filteredApps.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortType = MutableStateFlow(SortType.TIME)
    val sortType: StateFlow<SortType> = _sortType.asStateFlow()

    private val _isDescending = MutableStateFlow(true)
    val isDescending: StateFlow<Boolean> = _isDescending.asStateFlow()

    private val _showSystemApps = MutableStateFlow(false)
    val showSystemApps: StateFlow<Boolean> = _showSystemApps.asStateFlow()

    private val _selectedApps = MutableStateFlow<Set<String>>(emptySet())
    val selectedApps: StateFlow<Set<String>> = _selectedApps.asStateFlow()

    private val _iconCache = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val iconCache: StateFlow<Map<String, ImageBitmap>> = _iconCache.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        loadApps()
    }

    fun loadApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = MyApplication.instance ?: return@launch
            val pm = context.packageManager
            val packages = pm.getInstalledPackages(0)
                .filter { it.packageName != context.packageName }

            val appList = packages.mapNotNull { pkgInfo ->
                val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
                AppInfo(
                    packageName = pkgInfo.packageName,
                    appName = appInfo.loadLabel(pm).toString(),
                    isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    installTime = pkgInfo.firstInstallTime
                )
            }

            _apps.value = appList
            _isLoading.value = false
            filterAndSort()

            val visiblePackages = appList.filter { !it.isSystem || _showSystemApps.value }
                .take(100)
            visiblePackages.forEach { app ->
                loadIcon(context, app.packageName)
            }
        }
    }

    private fun loadIcon(context: Context, packageName: String) {
        if (_iconCache.value.containsKey(packageName)) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pm = context.packageManager
                val drawable = pm.getApplicationIcon(packageName)
                val size = 128
                val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, size, size)
                drawable.draw(canvas)
                _iconCache.update { it + (packageName to bitmap.asImageBitmap()) }
            } catch (e: Exception) {}
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        filterAndSort()
    }

    fun setSortType(type: SortType) {
        _sortType.value = type
        filterAndSort()
    }

    fun toggleOrder() {
        _isDescending.value = !_isDescending.value
        filterAndSort()
    }

    fun toggleShowSystemApps() {
        _showSystemApps.value = !_showSystemApps.value
        filterAndSort()
        val context = MyApplication.instance ?: return
        _filteredApps.value.forEach { app ->
            loadIcon(context, app.packageName)
        }
    }

    fun toggleSelection(packageName: String) {
        val current = _selectedApps.value.toMutableSet()
        if (current.contains(packageName)) current.remove(packageName) else current.add(packageName)
        _selectedApps.value = current
    }

    fun selectAllVisible() {
        val visiblePackages = _filteredApps.value.map { it.packageName }.toSet()
        val current = _selectedApps.value.toMutableSet()
        current.addAll(visiblePackages)
        _selectedApps.value = current
    }

    fun clearSelection() {
        _selectedApps.value = emptySet()
    }

    private fun filterAndSort() {
        val query = _searchQuery.value.trim().lowercase()
        val showSystem = _showSystemApps.value
        val sort = _sortType.value
        val desc = _isDescending.value

        var filtered = _apps.value.filter { app ->
            if (!showSystem && app.isSystem) return@filter false
            if (query.isNotEmpty()) {
                if (!app.appName.lowercase().contains(query) &&
                    !app.packageName.lowercase().contains(query)) {
                    return@filter false
                }
            }
            true
        }

        filtered = when (sort) {
            SortType.TIME -> filtered.sortedBy { it.installTime }
            SortType.NAME -> filtered.sortedBy { it.appName }
            SortType.PACKAGE -> filtered.sortedBy { it.packageName }
        }

        if (desc) filtered = filtered.reversed()

        _filteredApps.value = filtered
    }
}
