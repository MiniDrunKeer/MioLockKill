package mio.lock.kill.core.aianalyze.provider

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import mio.lock.kill.core.aianalyze.ai.AiApiType
import mio.lock.kill.core.aianalyze.ai.AiProvider
import org.json.JSONArray
import org.json.JSONObject

object AiProviderStore {

    private const val PREFS = "ai_providers"
    private const val KEY_LIST = "providers"
    private const val KEY_ACTIVE = "active_id"

    private fun prefs(context: Context) = try {
        val master = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS,
            master,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    fun load(context: Context): List<AiProvider> {
        val json = prefs(context).getString(KEY_LIST, null) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let(::fromJson)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, list: List<AiProvider>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        prefs(context).edit().putString(KEY_LIST, arr.toString()).apply()
    }

    fun add(context: Context, provider: AiProvider) {
        val list = load(context).toMutableList()
        list.add(provider)
        save(context, list)
    }

    fun update(context: Context, provider: AiProvider) {
        val list = load(context).map { if (it.id == provider.id) provider else it }
        save(context, list)
    }

    fun delete(context: Context, id: String) {
        val list = load(context).filterNot { it.id == id }
        save(context, list)
        if (getActiveId(context) == id) setActiveId(context, null)
    }

    fun getActiveId(context: Context): String? =
        prefs(context).getString(KEY_ACTIVE, null)

    fun setActiveId(context: Context, id: String?) {
        prefs(context).edit().apply {
            if (id == null) remove(KEY_ACTIVE) else putString(KEY_ACTIVE, id)
        }.apply()
    }

    fun getActive(context: Context): AiProvider? {
        val id = getActiveId(context) ?: return null
        return load(context).firstOrNull { it.id == id }
    }

    private fun toJson(p: AiProvider): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("name", p.name)
        put("type", p.type.name)
        put("baseUrl", p.baseUrl)
        put("apiKey", p.apiKey)
        put("model", p.model)
        put("maxTokens", p.maxTokens)
        put("temperature", p.temperature.toDouble())
        put("timeoutSeconds", p.timeoutSeconds)
    }

    private fun fromJson(o: JSONObject): AiProvider = AiProvider(
        id = o.optString("id"),
        name = o.optString("name"),
        type = runCatching { AiApiType.valueOf(o.optString("type")) }
            .getOrDefault(AiApiType.OPENAI_COMPAT),
        baseUrl = o.optString("baseUrl"),
        apiKey = o.optString("apiKey"),
        model = o.optString("model"),
        maxTokens = o.optInt("maxTokens", 4096),
        temperature = o.optDouble("temperature", 0.3).toFloat(),
        timeoutSeconds = o.optInt("timeoutSeconds", 60),
    )
}
