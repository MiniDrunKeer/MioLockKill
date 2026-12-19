package mio.lock.kill.core.aianalyze.ai

import mio.lock.kill.core.net.HttpUtil
import org.json.JSONArray
import org.json.JSONObject

class OpenAiCompatClient(private val provider: AiProvider) : AiClient {

    override suspend fun chat(
        messages: List<ChatMessage>,
        tools: List<ToolDef>?
    ): ChatResponse {
        val body = JSONObject().apply {
            put("model", provider.model)
            put("messages", JSONArray().apply {
                messages.forEach { put(it.toOpenAiJson()) }
            })
            put("max_tokens", provider.maxTokens)
            put("temperature", provider.temperature.toDouble())
            if (!tools.isNullOrEmpty()) {
                put("tools", JSONArray().apply {
                    tools.forEach { put(it.toOpenAiJson()) }
                })
            }
        }

        val url = normalizeUrl(provider.baseUrl, "chat/completions")
        val resp = HttpUtil.httpRequest(
            url = url,
            method = "POST",
            headers = mapOf(
                "Authorization" to "Bearer ${provider.apiKey}",
                "Content-Type" to "application/json; charset=utf-8"
            ),
            body = body.toString(),
            timeoutSeconds = provider.timeoutSeconds.coerceAtLeast(120),
        )

        val json = JSONObject(resp)
        if (json.has("error")) {
            val err = json.optJSONObject("error")
            throw RuntimeException(err?.optString("message") ?: "AI 请求失败")
        }

        val choice = json.optJSONArray("choices")?.optJSONObject(0)
            ?: throw RuntimeException("响应无 choices：${resp.take(300)}")
        val msg = choice.optJSONObject("message")
            ?: throw RuntimeException("响应无 message")

        val content = msg.optString("content", "").takeIf { it.isNotBlank() }
        val toolCalls = mutableListOf<ToolCall>()
        msg.optJSONArray("tool_calls")?.let { arr ->
            for (i in 0 until arr.length()) {
                val tc = arr.optJSONObject(i) ?: continue
                val fn = tc.optJSONObject("function") ?: continue
                toolCalls.add(ToolCall(
                    id = tc.optString("id"),
                    name = fn.optString("name"),
                    argumentsJson = fn.optString("arguments", "{}"),
                ))
            }
        }
        return ChatResponse(content, toolCalls)
    }

    override suspend fun testConnection(): Result<String> = runCatching {
        val body = JSONObject().apply {
            put("model", provider.model)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", "hi")
                })
            })
            put("max_tokens", 16)
        }
        val url = normalizeUrl(provider.baseUrl, "chat/completions")
        val resp = HttpUtil.httpRequest(
            url = url,
            method = "POST",
            headers = mapOf(
                "Authorization" to "Bearer ${provider.apiKey}",
                "Content-Type" to "application/json; charset=utf-8"
            ),
            body = body.toString(),
            timeoutSeconds = 60,
        )
        resp
    }

    override suspend fun listModels(): Result<List<String>> = runCatching {
        val candidates = listOf(
            normalizeUrl(provider.baseUrl, "models"),
            normalizeUrl(provider.baseUrl.removeSuffix("/v1"), "models"),
            normalizeUrl(provider.baseUrl, "v1/models"),
        ).distinct()

        var lastErr: String? = null
        for (url in candidates) {
            try {
                val resp = HttpUtil.httpRequest(
                    url = url,
                    method = "GET",
                    headers = mapOf("Authorization" to "Bearer ${provider.apiKey}"),
                    timeoutSeconds = 60,
                )
                val json = JSONObject(resp)
                val arr = json.optJSONArray("data") ?: json.optJSONArray("models")
                if (arr != null) {
                    val list = (0 until arr.length()).mapNotNull {
                        val o = arr.optJSONObject(it) ?: return@mapNotNull null
                        o.optString("id").ifBlank { o.optString("name") }
                    }.filter { it.isNotBlank() }.sorted()
                    if (list.isNotEmpty()) return@runCatching list
                }
                lastErr = "响应无 data：${resp.take(200)}"
            } catch (e: Exception) {
                lastErr = "${e.javaClass.simpleName}: ${e.message ?: "(no message)"}"
            }
        }
        throw RuntimeException(lastErr ?: "未拉到任何模型")
    }

    private fun normalizeUrl(base: String, path: String): String {
        return "${base.trimEnd('/')}/$path"
    }
}
