package mio.lock.kill.core.virus

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 病毒库仓库。
 *
 * 负责规则的持久化与远程同步。
 * 规则全部存放在云端文档，本地只做缓存，不内置任何名单。
 */
object VirusRepository {

    private const val TAG = "VirusRepository"
    private const val PREFS = "virus_repo"
    private const val KEY_RULES = "rules_json"
    private const val KEY_UPDATED_AT = "rules_updated_at"
    private const val KEY_IGNORED = "ignored_packages"

    fun load(context: Context): List<VirusEntry> {
        val raw = runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_RULES, null)
        }.getOrNull()

        if (raw.isNullOrBlank()) return emptyList()

        return runCatching { VirusDatabase.parse(raw) }
            .getOrElse {
                Log.e(TAG, "本地规则解析失败", it)
                emptyList()
            }
    }

    fun save(context: Context, rules: List<VirusEntry>): Boolean {
        return runCatching {
            val json = encode(rules)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_RULES, json)
                .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
                .apply()
            VirusDatabase.install(rules)
            Log.i(TAG, "规则已保存：" + rules.size + " 条")
            true
        }.getOrElse {
            Log.e(TAG, "保存规则失败", it)
            false
        }
    }

    fun updatedAt(context: Context): Long =
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_UPDATED_AT, 0L)
        }.getOrDefault(0L)
    /** 单条启用/停用 */
    fun setEnabled(context: Context, id: String, enabled: Boolean): Boolean {
        val list = load(context).map { if (it.id == id) it.copy(enabled = enabled) else it }
        return save(context, list)
    }

    /** 清空本地规则（客户端不内置任何名单） */
    fun resetToBuiltin(context: Context): Boolean = save(context, emptyList())


    fun encode(rules: List<VirusEntry>): String {
        val arr = JSONArray()
        rules.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("name", e.name)
                put("level", e.level)
                put("packageName", e.packageName)
                put("nameKeyword", e.nameKeyword)
                put("certHash", e.certHash)
                put("action", e.action)
                put("description", e.description)
                put("authorQq", e.authorQq)
                put("enabled", e.enabled)
            })
        }
        return JSONObject().put("version", 1).put("rules", arr).toString()
    }
    sealed interface SyncResult {
        data object AlreadyLatest : SyncResult
        data class Updated(val count: Int) : SyncResult
        data class Failed(val msg: String) : SyncResult
    }

    /**
     * 拉取远程病毒库。
     *
     * 远程为准：本地旧规则不参与合并，避免过期名单残留。
     */
    suspend fun syncRemote(context: Context): SyncResult = withContext(Dispatchers.IO) {
        val doc = VirusApi.fetchRules()
        if (!doc.ok) {
            Log.w(TAG, "拉取失败: " + doc.msg)
            return@withContext SyncResult.Failed(doc.msg)
        }
        if (doc.content.isBlank()) {
            return@withContext SyncResult.Failed("远程文档为空")
        }

        // 云端内容为密文，先解密；兼容旧版明文
        val plain = VirusCrypto.toPlainText(doc.content)
        if (plain.isNullOrBlank()) {
            Log.w(TAG, "解密失败，内容长度 " + doc.content.length)
            return@withContext SyncResult.Failed("内容解密失败")
        }

        val remote: List<VirusEntry> = try {
            VirusDatabase.parse(plain)
        } catch (e: Throwable) {
            Log.e(TAG, "解析远程规则失败", e)
            return@withContext SyncResult.Failed("规则格式错误")
        }

        val json = encode(remote)
        val local = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_RULES, null)

        if (json == local) {
            return@withContext SyncResult.AlreadyLatest
        }
        if (save(context, remote)) {
            return@withContext SyncResult.Updated(remote.size)
        }
        return@withContext SyncResult.Failed("写入失败")
    }

    // ============================================================
    // 忽略名单
    // ============================================================

    fun ignoredPackages(context: Context): Set<String> =
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_IGNORED, emptySet()) ?: emptySet()
        }.getOrDefault(emptySet())

    fun isIgnored(context: Context, packageName: String): Boolean =
        ignoredPackages(context).contains(packageName)

    fun ignore(context: Context, packageName: String) {
        val set = ignoredPackages(context).toMutableSet()
        set.add(packageName)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_IGNORED, set).apply()
    }

    fun unignore(context: Context, packageName: String) {
        val set = ignoredPackages(context).toMutableSet()
        set.remove(packageName)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_IGNORED, set).apply()
    }

    fun clearIgnored(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_IGNORED).apply()
    }
}
