package mio.lock.kill.core.guard

import android.content.Context
import android.util.Log

/**
 * 白名单存储。
 *
 * 白名单内的包永不被守护处置，用于避免误伤。
 */
object WhitelistStore {

    private const val TAG = "WhitelistStore"
    private const val PREFS = "guard_prefs"
    private const val KEY_WHITELIST = "whitelist"

    fun load(context: Context): Set<String> = runCatching {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_WHITELIST, emptySet())
            ?.toSet()
            ?: emptySet()
    }.getOrDefault(emptySet())

    fun save(context: Context, list: Set<String>): Boolean = runCatching {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_WHITELIST, list)
            .apply()
        // 同步给防护脚本（会话白名单 / 隔离区共用同一份）
        runCatching { mio.lock.kill.core.protect.ProtectGuard.syncWhitelist(context) }
        true
    }.getOrElse {
        Log.e(TAG, "保存白名单失败", it)
        false
    }

    fun add(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val list = load(context).toMutableSet()
        if (!list.add(packageName)) return true
        return save(context, list)
    }

    fun remove(context: Context, packageName: String): Boolean {
        val list = load(context).toMutableSet()
        if (!list.remove(packageName)) return true
        return save(context, list)
    }

    fun contains(context: Context, packageName: String): Boolean =
        load(context).contains(packageName)

    fun toggle(context: Context, packageName: String): Boolean {
        return if (contains(context, packageName)) {
            remove(context, packageName)
        } else {
            add(context, packageName)
        }
    }
}
