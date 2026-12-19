package mio.lock.kill.core.virus

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 扫描白名单（**独立**于防护白名单）。
 *
 * 防护用的 user_whitelist 在 protection_prefs 里，语义是"不拦截这些应用的弹窗/命令"。
 * 这里单独存一份 scan_whitelist，语义是"扫描时跳过、不报毒"，两者互不影响。
 *
 * 存 JSON 而不是 StringSet，是为了记住加入时间和来源，列表能按时间排序展示。
 */
object ScanWhitelist {

    private const val PREFS = "scan_whitelist_prefs"
    private const val KEY_ITEMS = "items"

    data class Item(
        val packageName: String,
        val appName: String = "",
        val addedAt: Long = 0L,
        /** 加入来源：manual 手动 / scan 扫描结果 */
        val source: String = "manual",
        /** 加入时命中的风险等级，便于回看 */
        val level: Int = 0,
        val note: String = ""
    )

    private val _items = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = _items.asStateFlow()

    fun load(context: Context): List<Item> {
        val raw = runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ITEMS, null)
        }.getOrNull()
        val list = parse(raw)
        _items.value = list
        return list
    }

    /** 已加载过一次就不再重复读盘 */
    fun ensureLoaded(context: Context) {
        if (_items.value.isEmpty()) load(context)
    }

    fun save(context: Context, items: List<Item>): Boolean = runCatching {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ITEMS, encode(items)).apply()
        _items.value = items
        true
    }.getOrDefault(false)

    fun packages(context: Context): Set<String> {
        ensureLoaded(context)
        return _items.value.map { it.packageName }.toSet()
    }

    fun contains(context: Context, packageName: String): Boolean {
        ensureLoaded(context)
        return _items.value.any { it.packageName == packageName }
    }

    /** 加入白名单（同包名只留一条，时间刷新） */
    fun add(context: Context, item: Item): Boolean {
        ensureLoaded(context)
        val now = if (item.addedAt > 0L) item.addedAt else System.currentTimeMillis()
        val list = _items.value.filterNot { it.packageName == item.packageName } +
                item.copy(addedAt = now)
        return save(context, list.sortedByDescending { it.addedAt })
    }

    fun remove(context: Context, packageName: String): Boolean {
        ensureLoaded(context)
        return save(context, _items.value.filterNot { it.packageName == packageName })
    }

    fun clear(context: Context): Boolean = save(context, emptyList())

    // ============================================================
    // 编解码
    // ============================================================

    private fun encode(items: List<Item>): String {
        val arr = JSONArray()
        items.forEach { i ->
            arr.put(JSONObject().apply {
                put("packageName", i.packageName)
                put("appName", i.appName)
                put("addedAt", i.addedAt)
                put("source", i.source)
                put("level", i.level)
                put("note", i.note)
            })
        }
        return JSONObject().put("version", 1).put("items", arr).toString()
    }

    private fun parse(raw: String?): List<Item> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("items") ?: JSONArray()
            (0 until arr.length()).mapNotNull { idx ->
                arr.optJSONObject(idx)?.let { o ->
                    val pkg = o.optString("packageName", "")
                    if (pkg.isBlank()) null else Item(
                        packageName = pkg,
                        appName = o.optString("appName", ""),
                        addedAt = o.optLong("addedAt", 0L),
                        source = o.optString("source", "manual"),
                        level = o.optInt("level", 0),
                        note = o.optString("note", "")
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
