package mio.lock.kill.core.aianalyze.ai

data class AiProvider(
    val id: String,
    val name: String,
    val type: AiApiType = AiApiType.OPENAI_COMPAT,
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val maxTokens: Int = 4096,
    val temperature: Float = 0.3f,
    val timeoutSeconds: Int = 60,
)
