package mio.lock.kill.sponsor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.util.Locale

@Stable
class SponsorListState(
    private val scope: CoroutineScope,
) {
    var sponsors by mutableStateOf<List<Sponsor>>(emptyList())
        private set

    var isLoading by mutableStateOf(true)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    /** 累计金额（BigDecimal 避免浮点误差） */
    val totalMoney: BigDecimal
        get() = sponsors.fold(BigDecimal.ZERO) { acc, s ->
            acc + (s.money.toBigDecimalOrNull() ?: BigDecimal.ZERO)
        }

    /** 形如 "¥1234.56" */
    val totalMoneyText: String
        get() = "¥" + String.format(Locale.CHINA, "%.2f", totalMoney)

    fun load() {
        scope.launch {
            isLoading = true
            error = null
            try {
                val list = withContext(Dispatchers.IO) {
                    SponsorRepository.fetchSponsorList()
                }
                sponsors = list
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "加载失败"
            } finally {
                isLoading = false
            }
        }
    }
}

@Composable
fun rememberSponsorListState(): SponsorListState {
    val scope = rememberCoroutineScope()
    val state = remember { SponsorListState(scope) }
    LaunchedEffect(Unit) { state.load() }
    return state
}

internal fun sponsorSubtitle(sponsor: Sponsor): String = buildString {
    if (sponsor.qqMasked.isNotBlank()) append("QQ: ${sponsor.qqMasked}")
    if (sponsor.addtime.isNotBlank()) {
        if (isNotEmpty()) append(" · ")
        append(sponsor.addtime)
    }
}