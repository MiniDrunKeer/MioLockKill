package mio.lock.kill.ui.common.viewmodel.whitelist

import android.content.Context
import android.content.SharedPreferences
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
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.MyApplication

class WhitelistViewModel : ViewModel() {

    private val _apps = MutableStateFlow<List<WhitelistAppData>>(emptyList())
    val apps: StateFlow<List<WhitelistAppData>> = _apps.asStateFlow()

    private val _iconCache = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val iconCache: StateFlow<Map<String, ImageBitmap>> = _iconCache.asStateFlow()

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "user_whitelist" || key == "builtin_whitelist" || key == "removed_builtin_whitelist") {
            load()
        }
    }

    init {
        load()

        MyApplication.instance
            ?.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
            ?.registerOnSharedPreferenceChangeListener(prefsListener)
    }

    override fun onCleared() {
        super.onCleared()
        MyApplication.instance
            ?.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
            ?.unregisterOnSharedPreferenceChangeListener(prefsListener)
    }

    fun load() {
        viewModelScope.launch {
            val context = MyApplication.instance ?: return@launch
            val prefs = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
            val builtin = prefs.getStringSet("builtin_whitelist", emptySet()) ?: emptySet()
            val user = prefs.getStringSet("user_whitelist", emptySet()) ?: emptySet()
            val removedBuiltin = prefs.getStringSet("removed_builtin_whitelist", emptySet()) ?: emptySet()
            val pm = context.packageManager

            val effectiveBuiltin = builtin - removedBuiltin

            val apps = (effectiveBuiltin + user).map { pkg ->
                val isBuiltin = effectiveBuiltin.contains(pkg)
                val appName = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (e: Exception) { pkg }
                WhitelistAppData(pkg, appName, isBuiltin)
            }.sortedBy { it.appName }

            _apps.value = apps

            apps.forEach { app ->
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

    /**
     * 移除白名单项
     * ★ 内置项：写入 removed_builtin_whitelist，从生效列表里排除（可恢复）
     * ★ 用户项：直接从 user_whitelist 删除
     */
    fun remove(pkg: String) {
        val context = MyApplication.instance ?: return
        val prefs = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
        val builtin = prefs.getStringSet("builtin_whitelist", emptySet()) ?: emptySet()

        if (builtin.contains(pkg)) {
            val removed = (prefs.getStringSet("removed_builtin_whitelist", emptySet()) ?: emptySet()).toMutableSet()
            removed.add(pkg)
            prefs.edit().putStringSet("removed_builtin_whitelist", removed).apply()
        } else {
            val user = (prefs.getStringSet("user_whitelist", emptySet()) ?: emptySet()).toMutableSet()
            user.remove(pkg)
            prefs.edit().putStringSet("user_whitelist", user).apply()
        }

        MyAccessibilityService.getInstance()?.removeFromWhitelist(pkg)
        _iconCache.update { it - pkg }
    }
fun removeBatch(pkgs: List<String>) {
    val context = MyApplication.instance ?: return
    val prefs = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
    val builtin = prefs.getStringSet("builtin_whitelist", emptySet()) ?: emptySet()
    val user = (prefs.getStringSet("user_whitelist", emptySet()) ?: emptySet()).toMutableSet()
    val removed = (prefs.getStringSet("removed_builtin_whitelist", emptySet()) ?: emptySet()).toMutableSet()

    pkgs.forEach { pkg ->
        if (builtin.contains(pkg)) removed.add(pkg)
        else user.remove(pkg)
        MyAccessibilityService.getInstance()?.removeFromWhitelist(pkg)
        _iconCache.update { it - pkg }
    }

    prefs.edit()
        .putStringSet("user_whitelist", user)
        .putStringSet("removed_builtin_whitelist", removed)
        .apply()
}
    fun add(pkgs: List<String>) {
        val context = MyApplication.instance ?: return
        val prefs = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
        val builtin = prefs.getStringSet("builtin_whitelist", emptySet()) ?: emptySet()
        val user = (prefs.getStringSet("user_whitelist", emptySet()) ?: emptySet()).toMutableSet()
        val removed = (prefs.getStringSet("removed_builtin_whitelist", emptySet()) ?: emptySet()).toMutableSet()

        var addedCount = 0
        pkgs.forEach { pkg ->
            if (removed.remove(pkg)) {
                addedCount++
            }
            if (!builtin.contains(pkg) && user.add(pkg)) addedCount++
        }

        prefs.edit()
            .putStringSet("user_whitelist", user)
            .putStringSet("removed_builtin_whitelist", removed)
            .apply()

        MyAccessibilityService.getInstance()?.setWhitelist(builtin - removed + user)
    }
}