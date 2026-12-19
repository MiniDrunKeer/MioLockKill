package mio.lock.kill.ui.common.viewmodel.update

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mio.lock.kill.MyApplication
import mio.lock.kill.ui.common.data.NoticeResult

data class NoticeUiState(
    val loading: Boolean = false,
    val content: String? = null,
    val show: Boolean = false
)

class NoticeViewModel : ViewModel() {

    private val prefs = MyApplication.instance
        ?.getSharedPreferences("notice_prefs", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(NoticeUiState())
    val uiState: StateFlow<NoticeUiState> = _uiState.asStateFlow()

    fun check() {
        if (_uiState.value.loading) return
        _uiState.update { it.copy(loading = true) }

        viewModelScope.launch {
            when (val r = NoticeRepository.fetchNotice()) {
                is NoticeResult.Success -> {
                    val content = r.notice.content
                    val lastRead = prefs?.getString("last_read_content", null)
                    val shouldShow = content.isNotBlank() && content != lastRead
                    _uiState.update {
                        it.copy(loading = false, content = content, show = shouldShow)
                    }
                }
                is NoticeResult.Failure -> {
                    _uiState.update { it.copy(loading = false) }
                }
            }
        }
    }

    fun markRead() {
        val content = _uiState.value.content ?: return
        prefs?.edit()?.putString("last_read_content", content)?.apply()
        _uiState.update { it.copy(show = false) }
    }
}