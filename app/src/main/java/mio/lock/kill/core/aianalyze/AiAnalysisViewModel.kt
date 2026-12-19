package mio.lock.kill.core.aianalyze

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.aianalyze.ai.AiClientFactory
import mio.lock.kill.core.aianalyze.provider.AiProviderStore

class AiAnalysisViewModel(app: Application) : AndroidViewModel(app) {

    private val context = app.applicationContext

    private val _state = MutableStateFlow(AiAnalysisState())
    val state: StateFlow<AiAnalysisState> = _state.asStateFlow()

    private val _history = MutableStateFlow<List<AiHistoryEntry>>(emptyList())
    val history: StateFlow<List<AiHistoryEntry>> = _history.asStateFlow()

    private var job: Job? = null

    init {
        val active = AiProviderStore.getActive(context)
        _state.update { it.copy(providerName = active?.name ?: "未配置") }
        loadHistory()
    }

    fun loadHistory() {
        _history.value = AiHistoryStore.load(context)
    }

    fun deleteHistory(id: String) {
        AiHistoryStore.delete(context, id)
        loadHistory()
    }

    fun clearHistory() {
        AiHistoryStore.clear(context)
        loadHistory()
    }

    fun refreshProvider() {
        val active = AiProviderStore.getActive(context)
        _state.update { it.copy(providerName = active?.name ?: "未配置") }
    }

    fun setSliderValue(v: Int) {
        val real = if (v >= 100) Int.MAX_VALUE else v
        _state.update { it.copy(sliderValue = v, realMaxSteps = real) }
    }

    fun setTryDecryptPassword(b: Boolean) {
        _state.update { it.copy(tryDecryptPassword = b) }
    }

    fun startAnalysis(packageName: String, appLabel: String) {
        if (job?.isActive == true) return

        val provider = AiProviderStore.getActive(context)
        if (provider == null) {
            _state.update { it.copy(error = "未配置 AI 提供商，请先在设置里添加") }
            return
        }
        if (provider.apiKey.isBlank() || provider.baseUrl.isBlank()) {
            _state.update { it.copy(error = "AI 提供商配置不完整（Base URL / API Key）") }
            return
        }

        val client = AiClientFactory.create(provider)
        val maxSteps = _state.value.realMaxSteps
        val decrypt = _state.value.tryDecryptPassword

        _state.update {
            it.copy(
                isAnalyzing = true, report = null, error = null,
                currentStep = "准备中…", stepCount = 0, steps = emptyList(),
                providerName = provider.name,
            )
        }

        job = viewModelScope.launch {
            try {
                val report = withContext(Dispatchers.IO) {
                    AiAnalyzer(context, client, maxSteps).analyze(
                        packageName = packageName,
                        tryDecryptPassword = decrypt,
                        onStep = { step, desc, detail ->
                            _state.update { s ->
                                s.copy(
                                    stepCount = step,
                                    currentStep = desc,
                                    steps = s.steps + AiStep(step, desc.substringBefore(" "), desc, detail)
                                )
                            }
                        }
                    )
                }
                _state.update {
                    it.copy(isAnalyzing = false, report = report, currentStep = "分析完成")
                }
                AiHistoryStore.add(context, AiHistoryEntry(
                    id = AiHistoryStore.newId(),
                    packageName = packageName,
                    appName = appLabel,
                    timestamp = System.currentTimeMillis(),
                    report = report,
                ))
                loadHistory()
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isAnalyzing = false,
                        error = e.message ?: e.javaClass.simpleName,
                        currentStep = "",
                    )
                }
            }
        }
    }

    fun cancel() {
        job?.cancel()
        _state.update { it.copy(isAnalyzing = false, currentStep = "已取消", steps = emptyList()) }
    }

    fun clearReport() {
        _state.update { it.copy(report = null, error = null, steps = emptyList()) }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    override fun onCleared() {
        super.onCleared()
        job?.cancel()
    }
}
