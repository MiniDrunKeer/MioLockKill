package mio.lock.kill.ui.miuix

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import mio.lock.kill.MyApplication
import mio.lock.kill.SoundKeyListener
import mio.lock.kill.ui.common.viewmodel.log.Log
import mio.lock.kill.ui.miuix.component.MiuixBottomBar
import mio.lock.kill.ui.miuix.component.MiuixFloatingBottomBar
import mio.lock.kill.ui.miuix.page.protect.MiuixProtectScreen
import mio.lock.kill.ui.miuix.page.setting.MiuixSettingsScreen
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop

import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

private const val TAG = "MiuixMainScaffold"

@Composable
fun MiuixMainScaffold(
    soundKeyListener: SoundKeyListener,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    mainPagerState: MainPagerState,
    scrollTo: String? = null,
    onScrollConsumed: () -> Unit = {}
) {
    val context = MyApplication.instance ?: return
    val prefs = context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)

    var useBlur by remember {
        mutableStateOf(prefs.getBoolean("miuix_use_blur", true))
    }
    var useFloatingBottomBar by remember {
        mutableStateOf(prefs.getBoolean("miuix_floating_bottom_bar", true))
    }

    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            Log.d(TAG, "设置变化: $key")
            when (key) {
                "miuix_use_blur" -> useBlur = prefs.getBoolean(key, true)
                "miuix_floating_bottom_bar" -> useFloatingBottomBar = prefs.getBoolean(key, true)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    LaunchedEffect(selectedTabIndex) {
        if (mainPagerState.pagerState.targetPage != selectedTabIndex) {
            mainPagerState.animateToPage(selectedTabIndex)
        }
    }

    LaunchedEffect(mainPagerState.pagerState) {
        snapshotFlow { mainPagerState.pagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collectLatest { page ->
                if (page != selectedTabIndex) {
                    onTabSelected(page)
                }
            }
    }

    val floatingBackdrop = if (useFloatingBottomBar) rememberLayerBackdrop() else null
    val blurBackdrop = rememberMiuixBlurBackdrop(!useFloatingBottomBar && useBlur)

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                if (!useFloatingBottomBar) {
                    MiuixBottomBar(
                        backdrop = blurBackdrop,
                        selectedTabIndex = selectedTabIndex,
                        onTabSelected = onTabSelected
                    )
                }
            }
        ) { innerPadding ->
            HorizontalPager(
                state = mainPagerState.pagerState,
                userScrollEnabled = true,
                overscrollEffect = null,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxSize()
                    // layerBackdrop 要在 padding 之前，覆盖整个可视区域，
                    // 否则底栏所在的底部条带不在录制范围内，滚到底部会没有折射
                    .then(
                        when {
                            useFloatingBottomBar && floatingBackdrop != null ->
                                Modifier.layerBackdrop(floatingBackdrop)
                            blurBackdrop != null ->
                                Modifier.layerBackdrop(blurBackdrop)
                            else -> Modifier
                        }
                    )
                    .padding(innerPadding)
            ) { page ->
                when (MiuixMainTab.entries[page]) {
                    MiuixMainTab.PROTECT -> MiuixProtectScreen()
                    MiuixMainTab.SCAN -> {
                        val ctx = MyApplication.instance
                        mio.lock.kill.ui.miuix.page.scan.MiuixScanScreen(
                            onOpenAppSelector = {
                                if (ctx != null) {
                                    val intent = android.content.Intent(ctx, mio.lock.kill.AppSelectorActivity::class.java).apply {
                                        putExtra(mio.lock.kill.AppSelectorActivity.EXTRA_MODE, mio.lock.kill.AppSelectorActivity.MODE_SINGLE)
                                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    ctx.startActivity(intent)
                                }
                            }
                        )
                    }
                    MiuixMainTab.SETTINGS -> MiuixSettingsScreen(
                        scrollTo = scrollTo,
                        onScrollConsumed = onScrollConsumed
                    )
                }
            }
        }

        if (useFloatingBottomBar && floatingBackdrop != null) {
            MiuixFloatingBottomBar(
                mainPagerState = mainPagerState,
                backdrop = floatingBackdrop
            )
        }
    }
}