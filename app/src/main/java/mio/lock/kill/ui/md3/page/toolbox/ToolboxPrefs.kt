package mio.lock.kill.ui.md3.page.toolbox

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 工具箱的收藏 / 最近使用 / 显示开关持久化。
 *
 * 只存工具 id 字符串，不存任何对象，避免枚举与 Compose 状态被序列化。
 */
object ToolboxPrefs {

    private const val FILE = "toolbox_prefs"
    private const val KEY_FAVORITES = "favorites"
    private const val KEY_RECENT = "recent"
    private const val KEY_SHOW_FAVORITES = "show_favorites"
    private const val KEY_SHOW_RECENT = "show_recent"
    private const val KEY_SHORTCUT_TITLES = "shortcut_titles"
    private const val KEY_SHORTCUT_ICONS = "shortcut_icons"

    /** 最近使用最多保留的条目数 */
    const val MAX_RECENT = 8

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // ---------- 显示开关（Compose 可观察） ----------
    var showFavorites by mutableStateOf(true)
        private set
    var showRecent by mutableStateOf(true)
        private set

    // ---------- 收藏 ----------
    private var _favorites: List<String> = emptyList()

    val favorites: List<String> get() = _favorites

    // ---------- 最近使用 ----------
    private var _recent: List<String> = emptyList()

    val recent: List<String> get() = _recent

    // ---------- 快捷方式自定义 ----------
    private var _shortcutTitles: Map<String, String> = emptyMap()

    private var _shortcutIcons: Map<String, String> = emptyMap()

    init {
        // 由 init(context) 首次加载
    }

    /** 应用启动时调用一次；重复调用只做刷新，不会重复注册 */
    fun init(context: Context) {
        val p = prefs(context)
        _favorites = p.getString(KEY_FAVORITES, "")!!.splitToList()
        _recent = p.getString(KEY_RECENT, "")!!.splitToList()
        _shortcutTitles = p.getString(KEY_SHORTCUT_TITLES, "")!!.splitToMap()
        _shortcutIcons = p.getString(KEY_SHORTCUT_ICONS, "")!!.splitToMap()
        showFavorites = p.getBoolean(KEY_SHOW_FAVORITES, true)
        showRecent = p.getBoolean(KEY_SHOW_RECENT, true)
        favoritesVersion++
    }

    /** 收藏/最近使用每次变化递增，用于触发 Compose 重组 */
    var favoritesVersion by mutableStateOf(0)
        private set

    // ---------- 收藏操作 ----------

    fun isFavorite(id: String): Boolean = _favorites.contains(id)

    fun toggleFavorite(context: Context, id: String): Boolean {
        _favorites = if (_favorites.contains(id)) {
            _favorites - id
        } else {
            _favorites + id
        }
        prefs(context).edit().putString(KEY_FAVORITES, _favorites.joinToString(",")).apply()
        favoritesVersion++
        return _favorites.contains(id)
    }

    // ---------- 最近使用操作 ----------

    /**
     * 记录一次使用：把它移到最前面，已存在则去重。
     */
    fun recordUsage(context: Context, id: String) {
        if (id.isBlank()) return
        val next = (listOf(id) + _recent.filter { it != id }).take(MAX_RECENT)
        if (next == _recent) return
        _recent = next
        prefs(context).edit().putString(KEY_RECENT, _recent.joinToString(",")).apply()
        favoritesVersion++
    }

    fun clearRecent(context: Context) {
        _recent = emptyList()
        prefs(context).edit().remove(KEY_RECENT).apply()
        favoritesVersion++
    }

    // ---------- 显示开关 ----------

    fun setShowFavorites(context: Context, show: Boolean) {
        showFavorites = show
        prefs(context).edit().putBoolean(KEY_SHOW_FAVORITES, show).apply()
    }

    fun setShowRecent(context: Context, show: Boolean) {
        showRecent = show
        prefs(context).edit().putBoolean(KEY_SHOW_RECENT, show).apply()
    }

    // ---------- 快捷方式自定义标题 / 图标 ----------

    fun shortcutTitle(id: String): String? = _shortcutTitles[id]

    fun setShortcutTitle(context: Context, id: String, title: String?) {
        _shortcutTitles = if (title.isNullOrBlank()) {
            _shortcutTitles - id
        } else {
            _shortcutTitles + (id to title)
        }
        prefs(context).edit()
            .putString(KEY_SHORTCUT_TITLES, _shortcutTitles.toJoinedString())
            .apply()
        favoritesVersion++
    }

    /** 图标类型：null=默认 app 图标，"zakko"=内置 zakko，自定义图片存文件路径 */
    fun shortcutIcon(id: String): String? = _shortcutIcons[id]

    fun setShortcutIcon(context: Context, id: String, value: String?) {
        _shortcutIcons = if (value.isNullOrBlank()) {
            _shortcutIcons - id
        } else {
            _shortcutIcons + (id to value)
        }
        prefs(context).edit()
            .putString(KEY_SHORTCUT_ICONS, _shortcutIcons.toJoinedString())
            .apply()
        favoritesVersion++
    }

    // ---------- 编解码辅助 ----------
    // 格式： k1=v1\u0001k2=v2 ；value 内部可能含逗号，因此键值对用 \u0001 分隔

    private fun String.splitToList(): List<String> =
        if (isBlank()) emptyList() else split(",").filter { it.isNotBlank() }

    private fun String.splitToMap(): Map<String, String> =
        if (isBlank()) emptyMap()
        else split('\u0001').mapNotNull { seg ->
            val i = seg.indexOf('=')
            if (i <= 0) null else seg.substring(0, i) to seg.substring(i + 1)
        }.toMap()

    private fun Map<String, String>.toJoinedString(): String =
        entries.joinToString("\u0001") { "${it.key}=${it.value}" }
}
