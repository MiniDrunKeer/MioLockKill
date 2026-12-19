package mio.lock.kill.ui.common.aianalyze

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.MyApplication

class AiAppPickerViewModel : ViewModel() {

    private val _all = MutableStateFlow<List<AiAppInfo>>(emptyList())
    private val _filtered = MutableStateFlow<List<AiAppInfo>>(emptyList())
    val filtered: StateFlow<List<AiAppInfo>> = _filtered.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(AiAppFilter.ALL)
    val filter: StateFlow<AiAppFilter> = _filter.asStateFlow()

    private val _sort = MutableStateFlow(AiAppSort.DANGER)
    val sort: StateFlow<AiAppSort> = _sort.asStateFlow()

    private val _showSystem = MutableStateFlow(false)
    val showSystem: StateFlow<Boolean> = _showSystem.asStateFlow()

    init {
        load()
    }

    fun load() {
        val ctx = MyApplication.instance ?: return
        viewModelScope.launch {
            _loading.value = true
            val list = withContext(Dispatchers.IO) { scanApps(ctx) }
            _all.value = list
            applyFilter()
            _loading.value = false
        }
    }

    fun setQuery(q: String) {
        _query.value = q
        applyFilter()
    }

    fun setFilter(f: AiAppFilter) {
        _filter.value = f
        applyFilter()
    }

    fun setSort(s: AiAppSort) {
        _sort.value = s
        applyFilter()
    }

    fun setShowSystem(b: Boolean) {
        _showSystem.value = b
        applyFilter()
    }

    private fun applyFilter() {
        val q = _query.value.trim().lowercase()
        val f = _filter.value
        val s = _sort.value
        val showSys = _showSystem.value

        var list = _all.value
        if (!showSys) list = list.filter { !it.isSystem }
        if (q.isNotEmpty()) {
            list = list.filter {
                it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
        list = when (f) {
            AiAppFilter.ALL -> list
            AiAppFilter.DANGER -> list.filter { it.dangerScore >= 3 }
            AiAppFilter.OVERLAY -> list.filter { it.hasOverlay }
            AiAppFilter.ACCESSIBILITY -> list.filter { it.hasAccessibility }
            AiAppFilter.DEVICE_ADMIN -> list.filter { it.hasDeviceAdmin }
        }
        list = when (s) {
            AiAppSort.RECENT -> list.sortedByDescending { it.installTime }
            AiAppSort.DANGER -> list.sortedByDescending { it.dangerScore }
            AiAppSort.NAME -> list.sortedBy { it.appName.lowercase() }
        }
        _filtered.value = list
    }

    // ==================== 扫描 ====================

    private fun scanApps(context: Context): List<AiAppInfo> {
        val pm = context.packageManager
        val myPkg = context.packageName

        // 一次性拿全局集合
        val overlayPkgs = getOverlayPkgs(context)
        val a11yPkgs = getAccessibilityPkgs(context)
        val adminPkgs = getDeviceAdminPkgs(context)

        val packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)

        return packages.mapNotNull { pkg ->
            val pkgName = pkg.packageName
            if (pkgName == myPkg) return@mapNotNull null
            val app = pkg.applicationInfo ?: return@mapNotNull null

            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val perms = pkg.requestedPermissions?.toSet() ?: emptySet()

            AiAppInfo(
                packageName = pkgName,
                appName = app.loadLabel(pm).toString(),
                isSystem = isSystem,
                installTime = pkg.firstInstallTime,
                hasOverlay = pkgName in overlayPkgs,
                hasAccessibility = pkgName in a11yPkgs,
                hasDeviceAdmin = pkgName in adminPkgs,
                hasSms = perms.contains("android.permission.SEND_SMS") ||
                        perms.contains("android.permission.RECEIVE_SMS") ||
                        perms.contains("android.permission.READ_SMS"),
                hasLocation = perms.contains("android.permission.ACCESS_FINE_LOCATION") ||
                        perms.contains("android.permission.ACCESS_COARSE_LOCATION"),
                hasContacts = perms.contains("android.permission.READ_CONTACTS") ||
                        perms.contains("android.permission.WRITE_CONTACTS"),
                hasCamera = perms.contains("android.permission.CAMERA"),
                hasRecord = perms.contains("android.permission.RECORD_AUDIO"),
                isEnabled = app.enabled,
            )
        }
    }

    private fun getOverlayPkgs(context: Context): Set<String> {
        val result = mutableSetOf<String>()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
                val pm = context.packageManager
                val packages = pm.getInstalledPackages(0)
                for (p in packages) {
                    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        appOps.unsafeCheckOpNoThrow(
                            AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                            p.applicationInfo?.uid ?: continue,
                            p.packageName
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        appOps.checkOpNoThrow(
                            AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                            p.applicationInfo?.uid ?: continue,
                            p.packageName
                        )
                    }
                    if (mode == AppOpsManager.MODE_ALLOWED) result.add(p.packageName)
                }
            } else {
                // Android 6 以下默认允许
            }
        } catch (_: Exception) {}
        return result
    }

    private fun getAccessibilityPkgs(context: Context): Set<String> {
        val result = mutableSetOf<String>()
        try {
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            val list = am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            list.forEach { info ->
                val pkg = info.resolveInfo?.serviceInfo?.packageName
                if (!pkg.isNullOrBlank()) result.add(pkg)
            }
        } catch (_: Exception) {}
        return result
    }

    private fun getDeviceAdminPkgs(context: Context): Set<String> {
        val result = mutableSetOf<String>()
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admins = dpm.activeAdmins ?: return result
            admins.forEach { it.packageName?.let { pkg -> result.add(pkg) } }
        } catch (_: Exception) {}
        return result
    }
}
