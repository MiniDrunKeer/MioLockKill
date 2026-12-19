package mio.lock.kill.core.aianalyze.ai

data class ChatResponse(
    val content: String?,
    val toolCalls: List<ToolCall>,
)
