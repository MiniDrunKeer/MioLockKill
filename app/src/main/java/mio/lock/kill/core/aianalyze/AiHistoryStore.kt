package mio.lock.kill.core.aianalyze

import android.content.Context
import mio.lock.kill.core.aianalyze.ai.AiReport
import mio.lock.kill.core.aianalyze.ai.Evidence
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class AiHistoryEntry(
    val id: String,
    val packageName: String,
    val appName: String,
    val timestamp: Long,
    val report: AiReport,
)

object AiHistoryStore {

    private const val PREFS = "ai_analysis_history"
    private const val KEY = "entries"
    private const val MAX = 50

    fun load(context: Context): List<AiHistoryEntry> {
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                parse(arr.optJSONObject(i) ?: return@mapNotNull null)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(context: Context, entry: AiHistoryEntry) {
        val list = load(context).toMutableList()
        list.add(0, entry)
        while (list.size > MAX) list.removeAt(list.size - 1)
        save(context, list)
    }

    fun delete(context: Context, id: String) {
        val list = load(context).filterNot { it.id == id }
        save(context, list)
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY).apply()
    }

    private fun save(context: Context, list: List<AiHistoryEntry>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    private fun toJson(e: AiHistoryEntry): JSONObject = JSONObject().apply {
        put("id", e.id)
        put("packageName", e.packageName)
        put("appName", e.appName)
        put("timestamp", e.timestamp)
        put("report", reportToJson(e.report))
    }

    private fun parse(o: JSONObject): AiHistoryEntry? = try {
        AiHistoryEntry(
            id = o.optString("id"),
            packageName = o.optString("packageName"),
            appName = o.optString("appName"),
            timestamp = o.optLong("timestamp"),
            report = reportFromJson(o.optJSONObject("report") ?: JSONObject()),
        )
    } catch (e: Exception) { null }

    private fun reportToJson(r: AiReport): JSONObject = JSONObject().apply {
        put("verdict", r.verdict)
        put("type", r.type)
        put("confidence", r.confidence)
        put("password", r.password ?: "")
        put("passwordMethod", r.passwordMethod ?: "")
        put("suggestion", r.suggestion)
        put("markdown", r.markdown)
        put("evidences", JSONArray().apply {
            r.evidences.forEach { e ->
                put(JSONObject().apply {
                    put("className", e.className)
                    put("code", e.code)
                    put("reason", e.reason)
                })
            }
        })
    }

    private fun reportFromJson(o: JSONObject): AiReport {
        val evidences = mutableListOf<Evidence>()
        o.optJSONArray("evidences")?.let { arr ->
            for (i in 0 until arr.length()) {
                val e = arr.optJSONObject(i) ?: continue
                evidences.add(Evidence(
                    className = e.optString("className"),
                    code = e.optString("code"),
                    reason = e.optString("reason"),
                ))
            }
        }
        return AiReport(
            verdict = o.optString("verdict", "unknown"),
            type = o.optString("type", "other"),
            confidence = o.optString("confidence", "low"),
            password = o.optString("password").takeIf { it.isNotBlank() },
            passwordMethod = o.optString("passwordMethod").takeIf { it.isNotBlank() },
            evidences = evidences,
            suggestion = o.optString("suggestion"),
            markdown = o.optString("markdown"),
        )
    }

    fun newId(): String = UUID.randomUUID().toString()
}
