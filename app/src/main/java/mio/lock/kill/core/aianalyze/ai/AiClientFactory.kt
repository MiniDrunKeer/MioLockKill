package mio.lock.kill.core.aianalyze.ai

object AiClientFactory {
    fun create(provider: AiProvider): AiClient = when (provider.type) {
        AiApiType.OPENAI_COMPAT -> OpenAiCompatClient(provider)
        AiApiType.CLAUDE -> ClaudeClient(provider)
    }
}
