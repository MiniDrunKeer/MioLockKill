package mio.lock.kill.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ThemeManager {
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_DYNAMIC = "use_dynamic_color"
    private const val KEY_MONET = "use_monet_seed"
    private const val KEY_MONET_COLOR = "monet_seed_color"
    private const val PREFS = "lock_killer_settings"

    private val _settings = MutableStateFlow(ThemeSettings())
    val settings: StateFlow<ThemeSettings> = _settings.asStateFlow()

    private var context: Context? = null

    fun init(context: Context) {
        this.context = context
        load()
        MiuixThemeManager.init(context)
    }

    fun load() {
        val ctx = context ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val modeName = prefs.getString(KEY_THEME_MODE, "SYSTEM") ?: "SYSTEM"
        val useDynamic = prefs.getBoolean(KEY_DYNAMIC, true)
        val useMonet = prefs.getBoolean(KEY_MONET, false)
        val monetColor = prefs.getInt(KEY_MONET_COLOR, 0)

        _settings.value = ThemeSettings(
            themeMode = try { ThemeMode.valueOf(modeName) } catch (e: Exception) { ThemeMode.SYSTEM },
            useDynamicColor = useDynamic,
            useMonetSeed = useMonet,
            monetSeedColor = monetColor
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        val ctx = context ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    /** 开启动态取色时，自动关闭莫奈种子色（互斥） */
    fun setUseDynamicColor(enabled: Boolean) {
        val ctx = context ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_DYNAMIC, enabled).apply()

        var newState = _settings.value.copy(useDynamicColor = enabled)
        if (enabled && newState.useMonetSeed) {
            prefs.edit().putBoolean(KEY_MONET, false).apply()
            newState = newState.copy(useMonetSeed = false)
        }
        _settings.value = newState
    }

    /** 开启莫奈种子色时，自动关闭动态取色（互斥） */
    fun setUseMonetSeed(enabled: Boolean) {
        val ctx = context ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_MONET, enabled).apply()

        var newState = _settings.value.copy(useMonetSeed = enabled)
        if (enabled && newState.useDynamicColor) {
            prefs.edit().putBoolean(KEY_DYNAMIC, false).apply()
            newState = newState.copy(useDynamicColor = false)
        }
        _settings.value = newState
    }

    /** 设置种子色，并自动启用种子色、关闭动态取色 */
    fun setMonetSeedColor(color: Int) {
        val ctx = context ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_MONET_COLOR, color)
            .putBoolean(KEY_MONET, true)
            .putBoolean(KEY_DYNAMIC, false)
            .apply()

        _settings.value = _settings.value.copy(
            monetSeedColor = color,
            useMonetSeed = true,
            useDynamicColor = false
        )
    }
}