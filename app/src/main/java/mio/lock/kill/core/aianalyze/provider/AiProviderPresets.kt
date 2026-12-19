package mio.lock.kill.core.aianalyze.provider

import mio.lock.kill.core.aianalyze.ai.AiApiType
import mio.lock.kill.core.aianalyze.ai.AiProvider

object AiProviderPresets {

    data class Preset(
        val name: String,
        val type: AiApiType,
        val baseUrl: String,
        val defaultModel: String,
        val hint: String = "",
    )

    val all: List<Preset> = listOf(
        Preset("OpenAI", AiApiType.OPENAI_COMPAT,
            "https://api.openai.com/v1", "gpt-4o-mini"),
        Preset("DeepSeek", AiApiType.OPENAI_COMPAT,
            "https://api.deepseek.com/v1", "deepseek-chat"),
        Preset("通义千问", AiApiType.OPENAI_COMPAT,
            "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
        Preset("Moonshot / Kimi", AiApiType.OPENAI_COMPAT,
            "https://api.moonshot.cn/v1", "moonshot-v1-8k"),
        Preset("智谱 GLM", AiApiType.OPENAI_COMPAT,
            "https://open.bigmodel.cn/api/paas/v4", "glm-4-flash"),
        Preset("硅基流动", AiApiType.OPENAI_COMPAT,
            "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-7B-Instruct"),
        Preset("Ollama 本地", AiApiType.OPENAI_COMPAT,
            "http://localhost:11434/v1", "qwen2.5:7b",
            "需要 Ollama 在本机运行"),
        Preset("Claude 原生", AiApiType.CLAUDE,
            "https://api.anthropic.com", "claude-sonnet-4-5"),
        Preset("自定义", AiApiType.OPENAI_COMPAT, "", ""),
    )

    fun find(name: String): Preset? = all.firstOrNull { it.name == name }

    fun toProvider(preset: Preset, apiKey: String): AiProvider = AiProvider(
        id = java.util.UUID.randomUUID().toString(),
        name = preset.name,
        type = preset.type,
        baseUrl = preset.baseUrl,
        apiKey = apiKey,
        model = preset.defaultModel,
    )
}
