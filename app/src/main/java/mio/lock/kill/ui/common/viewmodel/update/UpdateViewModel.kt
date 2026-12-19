package mio.lock.kill.ui.common.viewmodel.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mio.lock.kill.BuildConfig
import mio.lock.kill.ui.common.data.UpdateInfo
import mio.lock.kill.ui.common.data.UpdateResult

data class UpdateUiState(
    val checking: Boolean = false,
    val info: UpdateInfo? = null,
    val hasUpdate: Boolean = false,
    val error: String? = null
)

class UpdateViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(UpdateUiState())
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    fun check(manual: Boolean = false) {
        if (_uiState.value.checking) return
        _uiState.update { it.copy(checking = true, error = null) }

        viewModelScope.launch {
            when (val r = UpdateRepository.checkUpdate()) {
                is UpdateResult.Success -> {
                    val info = r.info
                    val shouldPrompt = info.updateSwitch && isNewer(info.version)
                    _uiState.update {
                        it.copy(
                            checking = false,
                            info = info,
                            hasUpdate = shouldPrompt
                        )
                    }
                }
                is UpdateResult.Failure -> {
                    _uiState.update {
                        it.copy(checking = false, error = if (manual) r.message else null)
                    }
                }
            }
        }
    }

    fun dismiss() {
        _uiState.update { it.copy(hasUpdate = false) }
    }

    /**
     * 远端版本是否比本地新。
     *
     * 兼容两种返回：
     *  - 纯数字：按 versionCode 比
     *  - x.y.z：按点分逐段比，跟 BuildConfig.VERSION_NAME 比
     */
    private fun isNewer(remote: String): Boolean {
        val r = remote.trim()
        if (r.isEmpty()) return false
        r.toIntOrNull()?.let { return it > BuildConfig.VERSION_CODE }
        return compareDotted(r, BuildConfig.VERSION_NAME) > 0
    }

    /** 点分版本逐段比较，缺失段补 0；非数字片段取其中数字 */
    private fun compareDotted(a: String, b: String): Int {
        val pa = splitVer(a)
        val pb = splitVer(b)
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    private fun splitVer(v: String): List<Int> =
        v.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
}
