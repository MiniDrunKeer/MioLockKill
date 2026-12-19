package mio.lock.kill.core.aianalyze

import mio.lock.kill.core.aianalyze.ai.AiReport

data class AiStep(
    val index: Int,
    val toolName: String,
    val summary: String,
    val detail: String,
)

data class AiAnalysisState(
    val isAnalyzing: Boolean = false,
    val currentStep: String = "",
    val stepCount: Int = 0,
    val sliderValue: Int = 30,
    val realMaxSteps: Int = 30,
    val tryDecryptPassword: Boolean = false,
    val steps: List<AiStep> = emptyList(),
    val report: AiReport? = null,
    val error: String? = null,
    val providerName: String = "",
) {
    val progress: Float
        get() = if (realMaxSteps <= 0 || realMaxSteps == Int.MAX_VALUE) 0f
        else (stepCount.toFloat() / realMaxSteps).coerceIn(0f, 1f)

    val maxStepsLabel: String
        get() = if (realMaxSteps == Int.MAX_VALUE) "不限" else realMaxSteps.toString()
}
