package mio.lock.kill.core.aianalyze.ai

interface AiClient {
    suspend fun chat(messages: List<ChatMessage>, tools: List<ToolDef>?): ChatResponse
    suspend fun testConnection(): Result<String>
    suspend fun listModels(): Result<List<String>>
}
