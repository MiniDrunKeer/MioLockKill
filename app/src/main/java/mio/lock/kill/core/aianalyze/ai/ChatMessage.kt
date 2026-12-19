package mio.lock.kill.core.aianalyze.ai

import org.json.JSONArray
import org.json.JSONObject

data class ToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
)

data class ChatMessage(
    val role: String,
    val content: String? = null,
    val toolCalls: List<ToolCall> = emptyList(),
    val toolCallId: String? = null,
) {
    fun toOpenAiJson(): JSONObject = JSONObject().apply {
        put("role", role)
        if (content != null) put("content", content)
        if (toolCalls.isNotEmpty()) {
            put("tool_calls", JSONArray().apply {
                toolCalls.forEach { tc ->
                    put(JSONObject().apply {
                        put("id", tc.id)
                        put("type", "function")
                        put("function", JSONObject().apply {
                            put("name", tc.name)
                            put("arguments", tc.argumentsJson)
                        })
                    })
                }
            })
        }
        if (toolCallId != null) put("tool_call_id", toolCallId)
    }

    fun toClaudeJson(): JSONObject = JSONObject().apply {
        put("role", if (role == "tool") "user" else role)
        if (role == "tool" && toolCallId != null) {
            put("content", JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "tool_result")
                    put("tool_use_id", toolCallId)
                    put("content", content ?: "")
                })
            })
        } else if (toolCalls.isNotEmpty()) {
            put("content", JSONArray().apply {
                if (content != null) put(JSONObject().apply {
                    put("type", "text")
                    put("text", content)
                })
                toolCalls.forEach { tc ->
                    put(JSONObject().apply {
                        put("type", "tool_use")
                        put("id", tc.id)
                        put("name", tc.name)
                        put("input", JSONObject(tc.argumentsJson))
                    })
                }
            })
        } else {
            put("content", content ?: "")
        }
    }

    companion object {
        fun user(text: String) = ChatMessage("user", text)
        fun system(text: String) = ChatMessage("system", text)
        fun assistant(content: String?, toolCalls: List<ToolCall>) =
            ChatMessage("assistant", content, toolCalls)
        fun toolResult(callId: String, result: String) =
            ChatMessage("tool", result, toolCallId = callId)
    }
}
