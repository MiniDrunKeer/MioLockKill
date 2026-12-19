package mio.lock.kill.core.aianalyze.ai

import org.json.JSONArray
import org.json.JSONObject

data class Evidence(
    val className: String,
    val code: String,
    val reason: String,
)

data class AiReport(
    val verdict: String,       // malicious / suspicious / clean
    val type: String,          // locker / privacy / billing / remote / clean / other
    val confidence: String,    // high / medium / low
    val password: String?,     // 锁机密码
    val passwordMethod: String?, // 解法
    val evidences: List<Evidence>,
    val suggestion: String,
    val markdown: String,
) {
    companion object {
        fun fromJson(json: String): AiReport? {
            return try {
                val o = JSONObject(json)
                val evidences = mutableListOf<Evidence>()
                o.optJSONArray("evidences")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val e = arr.optJSONObject(i) ?: continue
                        evidences.add(
                            Evidence(
                                className = e.optString("className"),
                                code = e.optString("code"),
                                reason = e.optString("reason"),
                            )
                        )
                    }
                }
                AiReport(
                    verdict = o.optString("verdict", "unknown"),
                    type = o.optString("type", "other"),
                    confidence = o.optString("confidence", "low"),
                    password = o.optString("password").takeIf { it.isNotBlank() },
                    passwordMethod = o.optString("passwordMethod").takeIf { it.isNotBlank() },
                    evidences = evidences,
                    suggestion = o.optString("suggestion"),
                    markdown = o.optString("markdown"),
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}
