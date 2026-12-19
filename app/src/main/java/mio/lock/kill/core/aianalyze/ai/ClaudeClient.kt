package mio.lock.kill.core.aianalyze.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mio.lock.kill.core.net.HttpUtil
import org.json.JSONArray
import org.json.JSONObject

class ClaudeClient(private val provider: AiProvider) : AiClient {

    override suspend fun chat(
        messages: List<ChatMessage>,
        tools: List<ToolDef>?
    ): ChatResponse = withContext(Dispatchers.IO) {
        val system = messages.firstOrNull { it.role == "system" }?.content ?: ""
        val rest = messages.filter { it.role != "system" }

        val body = JSONObject().apply {
            put("model", provider.model)
            put("max_tokens", provider.maxTokens)
            if (system.isNotBlank()) put("system", system)
            put("messages", JSONArray().apply {
                rest.forEach { put(it.toClaudeJson()) }
            })
            if (!tools.isNullOrEmpty()) {
                put("tools", JSONArray().apply {
                    tools.forEach { put(it.toClaudeJson()) }
                })
            }
        }

        val url = normalizeUrl(provider.baseUrl, "v1/messages")
        val resp = HttpUtil.postJson(
            url = url,
            body = body.toString(),
            headers = mapOf(
                "x-api-key" to provider.apiKey,
                "anthropic-version" to "2023-06-01",
                "Content-Type" to "application/json"
            ),
            timeoutSeconds = provider.timeoutSeconds
        )

        val json = JSONObject(resp)
        if (json.has("error")) {
            val err = json.optJSONObject("error")
            throw RuntimeException(err?.optString("message") ?: "AI 请求失败")
        }

        val content = StringBuilder()
        val toolCalls = mutableListOf<ToolCall>()
        json.optJSONArray("content")?.let { arr ->
            for (i in 0 until arr.length()) {
                val block = arr.optJSONObject(i) ?: continue
                when (block.optString("type")) {
                    "text" -> content.append(block.optString("text", ""))
                    "tool_use" -> toolCalls.add(
                        ToolCall(
                            id = block.optString("id"),
                            name = block.optString("name"),
                            argumentsJson = block.optJSONObject("input")?.toString() ?: "{}",
                        )
                    )
                }
            }
        }

        ChatResponse(
            content.toString().takeIf { it.isNotBlank() },
            toolCalls
        )
    }

    override suspend fun testConnection(): Result<String> = runCatching {
        val body = JSONObject().apply {
            put("model", provider.model)
            put("max_tokens", 16)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", "hi")
                })
            })
        }
        val url = normalizeUrl(provider.baseUrl, "v1/messages")
        val resp = HttpUtil.postJson(
            url = url,
            body = body.toString(),
            headers = mapOf(
                "x-api-key" to provider.apiKey,
                "anthropic-version" to "2023-06-01",
                "Content-Type" to "application/json"
            ),
            timeoutSeconds = provider.timeoutSeconds
        )
        JSONObject(resp).toString()
    }

    private fun normalizeUrl(base: String, path: String): String {
        val b = base.trimEnd('/')
        return "$b/$path"
    }

    override suspend fun listModels(): Result<List<String>> = Result.success(
        listOf(
            "claude-sonnet-4-5",
            "claude-opus-4-5",
            "claude-haiku-4-5",
            "claude-3-5-sonnet-20241022",
            "claude-3-5-haiku-20241022",
        )
    )
}
