package mio.lock.kill.ui.miuix

import android.os.Build
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MainPagerState(
    val pagerState: PagerState,
    private val scope: CoroutineScope
) {
    fun animateToPage(index: Int) {
        scope.launch {
            pagerState.animateScrollToPage(index)
        }
    }
}

@Composable
fun rememberMainPagerState(
    initialPage: Int = 0,
    pageCount: Int
): MainPagerState {
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { pageCount }
    )
    val scope = rememberCoroutineScope()
    return remember(pagerState, scope) {
        MainPagerState(pagerState, scope)
    }
}

@Composable
fun rememberMiuixBlurBackdrop(enableBlur: Boolean): LayerBackdrop? {
    if (!enableBlur || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val surfaceColor = MiuixTheme.colorScheme.surface
    return rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }
}