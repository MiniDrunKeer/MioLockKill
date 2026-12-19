package mio.lock.kill.core.guard

import android.content.Context
import android.content.SharedPreferences
import android.util.Log

/**
 * 命令拦截配置。
 *
 * 三个层级：
 *  1. [isGlobalBlockEnabled] 全局总开关
 *  2. [isBlockEnabledFor]    按应用的拦截开关
 *  3. [WhitelistStore]       白名单内的包永不拦截
 *
 * 另外支持按命令类别细分拦截（kill / freeze / uninstall / pm 等）。
 */
object InterceptConfig {

    private const val TAG = "InterceptConfig"
    private const val PREFS = "intercept_prefs"

    private const val KEY_GLOBAL_ENABLED = "global_enabled"
    private const val KEY_APP_ENABLED_PREFIX = "app_enabled_"
    private const val KEY_CATEGORY_PREFIX = "cat_"

    /** 命令类别 */
    enum class Category(val id: String, val label: String) {
        KILL("kill", "杀进程"),
        FREEZE("freeze", "冻结应用"),
        UNINSTALL("uninstall", "卸载应用"),
        DISABLE("disable", "禁用应用"),
        SUSPEND("suspend", "挂起应用"),
        PERMISSION("permission", "修改权限"),
        SHELL("shell", "执行任意命令");

        companion object {
            fun fromId(id: String): Category? = entries.firstOrNull { it.id == id }
        }
    }

    /** 默认开启的类别 */
    private val DEFAULT_CATEGORIES = setOf(
        Category.KILL.id,
        Category.FREEZE.id,
        Category.UNINSTALL.id,
        Category.DISABLE.id,
        Category.SUSPEND.id
    )

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------- 全局开关 ----------

    fun isGlobalBlockEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GLOBAL_ENABLED, true)

    fun setGlobalBlockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_GLOBAL_ENABLED, enabled).apply()
    }

    // ---------- 按应用开关 ----------

    /**
     * 该应用的命令是否受拦截。
     *
     * 默认：已授权应用默认开启拦截（保护它们不被别人动）。
     */
    fun isBlockEnabledFor(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return prefs(context).getBoolean(KEY_APP_ENABLED_PREFIX + packageName, true)
    }

    fun setBlockEnabledFor(context: Context, packageName: String, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_APP_ENABLED_PREFIX + packageName, enabled).apply()
        Log.i(TAG, "app intercept $packageName -> $enabled")
    }

    // ---------- 类别开关 ----------

    fun enabledCategories(context: Context): Set<String> {
        val saved = prefs(context).getStringSet(KEY_CATEGORY_PREFIX + "all", null)
        return saved ?: DEFAULT_CATEGORIES
    }

    fun setCategoryEnabled(context: Context, category: Category, enabled: Boolean) {
        val current = enabledCategories(context).toMutableSet()
        if (enabled) current.add(category.id) else current.remove(category.id)
        prefs(context).edit().putStringSet(KEY_CATEGORY_PREFIX + "all", current).apply()
    }

    fun isCategoryEnabled(context: Context, category: Category): Boolean =
        enabledCategories(context).contains(category.id)

    // ---------- 综合判定 ----------

    /**
     * 判断某条命令是否应该拦截。
     *
     * @param callerPackage 发起命令的应用
     * @param command      原始命令文本
     * @return null 表示放行，否则返回拦截原因
     */
    fun shouldBlock(context: Context, callerPackage: String, command: String): String? {
        // 1. 全局关闭则不拦
        if (!isGlobalBlockEnabled(context)) return null

        // 2. 白名单放行
        if (WhitelistStore.contains(context, callerPackage)) {
            return null
        }

        // 3. 该应用未开启拦截则放行
        if (!isBlockEnabledFor(context, callerPackage)) return null

        // 4. 判断命令类别
        val category = classify(command) ?: return null
        if (!isCategoryEnabled(context, category)) return null

        // 5. 命令目标是受保护应用则必须拦
        val target = extractTargetPackage(command)
        val protected = target != null && isProtectedTarget(context, target)

        return when {
            protected -> "试图对受保护应用执行「${category.label}」：$target"
            else -> "执行「${category.label}」命令：${command.take(80)}"
        }
    }

    /** 受保护的目标（自己 + 白名单） */
    private fun isProtectedTarget(context: Context, target: String): Boolean {
        if (target == context.packageName) return true
        return WhitelistStore.contains(context, target)
    }

    /**
     * 命令分类。
     *
     * 用一个保守的正则列表，命中即归类。
     */
    fun classify(command: String): Category? {
        val c = command

        // 卸载
        if (Regex("\\b(pm\\s+uninstall|cmd\\s+package\\s+uninstall)\\b").containsMatchIn(c)) {
            return Category.UNINSTALL
        }
        // 禁用
        if (Regex("\\bpm\\s+disable(-user)?\\b").containsMatchIn(c)) {
            return Category.DISABLE
        }
        // 挂起
        if (Regex("\\b(pm\\s+suspend|cmd\\s+package\\s+suspend)\\b").containsMatchIn(c)) {
            return Category.SUSPEND
        }
        // 冻结（含 pm disable / pm suspend / am force-stop 组合）
        if (Regex("\\b(pm\\s+disable|pm\\s+suspend|freeze)\\b").containsMatchIn(c)) {
            return Category.FREEZE
        }
        // 杀进程
        if (Regex("\\b(am\\s+force-stop|killall|pkill|kill\\s+-9)\\b").containsMatchIn(c)) {
            return Category.KILL
        }
        // 修改权限
        if (Regex("\\b(pm\\s+grant|pm\\s+revoke|appops\\s+set)\\b").containsMatchIn(c)) {
            return Category.PERMISSION
        }

        return null
    }

    /**
     * 从命令中提取目标包名。
     */
    fun extractTargetPackage(command: String): String? {
        // 常见形式：pm uninstall --user 0 com.xxx / am force-stop com.xxx
        val pkgRegex = Regex("[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+){1,}")
        val candidates = pkgRegex.findAll(command)
            .map { it.value }
            .filter { !it.startsWith("android.") || it.count { ch -> ch == '.' } >= 2 }
            .filter { it != "android.intent.action" && !it.contains("intent") }
            .toList()

        // 取最后一个包名格式的 token（通常就是目标）
        return candidates.lastOrNull { p ->
            p != "android" &&
                    !p.startsWith("mio.lock.kill.") &&
                    p.contains(".")
        } ?: candidates.lastOrNull()
    }
}
