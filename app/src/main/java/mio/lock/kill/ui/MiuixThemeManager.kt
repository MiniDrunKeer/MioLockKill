package mio.lock.kill.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

object MiuixThemeManager {

    private const val PREFS = "lock_killer_settings"
    private const val KEY_UI_STYLE = "ui_style"
    private const val KEY_COLOR_SPEC = "miuix_color_spec"
    private const val KEY_PALETTE_STYLE = "miuix_palette_style"

    // ---- uiStyle ----
    private val _uiStyle = MutableStateFlow(UiStyle.MD3)
    val uiStyle: StateFlow<UiStyle> = _uiStyle.asStateFlow()

    // ---- 色彩规范（仅 Miuix）----
    private val _colorSpec = MutableStateFlow(ThemeColorSpec.Spec2021)
    val colorSpec: StateFlow<ThemeColorSpec> = _colorSpec.asStateFlow()

    // ---- 调色板风格（仅 Miuix）----
    private val _paletteStyle = MutableStateFlow(ThemePaletteStyle.TonalSpot)
    val paletteStyle: StateFlow<ThemePaletteStyle> = _paletteStyle.asStateFlow()

    private var context: Context? = null

    fun init(context: Context) {
        this.context = context
        load()
    }

    fun load() {
        val ctx = context ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        // uiStyle
        val styleName = prefs.getString(KEY_UI_STYLE, "MD3") ?: "MD3"
        _uiStyle.value = try {
            UiStyle.valueOf(styleName)
        } catch (e: Exception) {
            UiStyle.MD3
        }

        // colorSpec
        val specName = prefs.getString(KEY_COLOR_SPEC, ThemeColorSpec.Spec2021.name)
            ?: ThemeColorSpec.Spec2021.name
        _colorSpec.value = try {
            ThemeColorSpec.valueOf(specName)
        } catch (e: Exception) {
            ThemeColorSpec.Spec2021
        }

        // paletteStyle
        val paletteName = prefs.getString(KEY_PALETTE_STYLE, ThemePaletteStyle.TonalSpot.name)
            ?: ThemePaletteStyle.TonalSpot.name
        _paletteStyle.value = try {
            ThemePaletteStyle.valueOf(paletteName)
        } catch (e: Exception) {
            ThemePaletteStyle.TonalSpot
        }
    }

    fun setUiStyle(style: UiStyle) {
        val ctx = context ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_UI_STYLE, style.name)
            .apply()
        _uiStyle.value = style
    }

    fun setColorSpec(spec: ThemeColorSpec) {
        val ctx = context ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_COLOR_SPEC, spec.name)
            .apply()
        _colorSpec.value = spec
    }

    fun setPaletteStyle(style: ThemePaletteStyle) {
        val ctx = context ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PALETTE_STYLE, style.name)
            .apply()
        _paletteStyle.value = style
    }
}