package mio.lock.kill.ui.md3

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import mio.lock.kill.SoundKeyListener
import mio.lock.kill.ui.md3.page.kernel.KernelScreen
import mio.lock.kill.ui.md3.page.protect.ProtectScreen
import mio.lock.kill.ui.md3.page.scan.ScanScreen
import mio.lock.kill.ui.md3.page.setting.SettingsScreen
import mio.lock.kill.ui.md3.page.toolbox.ToolRegistry
import mio.lock.kill.ui.md3.page.iapp.IappDecryptScreen
import mio.lock.kill.ui.md3.page.ncm.NcmDumpScreen
import mio.lock.kill.ui.md3.page.toolbox.ToolboxScreen
import mio.lock.kill.ui.miuix.component.FloatingBarTab
import mio.lock.kill.ui.miuix.component.LiquidGlassBottomBar
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

enum class SubPage { NONE, KPM, IAPP, NCM }

@Composable
fun MainScaffold(
    soundKeyListener: SoundKeyListener,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    scrollTo: String? = null,
    onScrollConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val selectedTab = MainTab.entries[selectedTabIndex]
    
    // 工具界面的子页面状态
    var currentSubPage by remember { mutableStateOf(SubPage.NONE) }

    // 液态玻璃底栏（开关：liquid_glass_bottom_bar）
    val prefs = remember(context) {
        context.getSharedPreferences("lock_killer_settings", android.content.Context.MODE_PRIVATE)
    }
    var useLiquidGlassBar by remember {
        mutableStateOf(prefs.getBoolean("liquid_glass_bottom_bar", false))
    }
    DisposableEffect(prefs) {
        val l = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "liquid_glass_bottom_bar") {
                useLiquidGlassBar = prefs.getBoolean(key, false)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(l)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(l) }
    }
    // backdrop 必须自己画出背景色再录制内容，否则层是空的，
    // 玻璃采样到透明会发灰（Miuix 那边就是这么做的）。
    val barSurface = MaterialTheme.colorScheme.surface
    val barBackdrop = rememberLayerBackdrop {
        drawRect(barSurface)
        drawContent()
    }

    // 监听防护页面发起的 Shizuku 跳转请求
    LaunchedEffect(ToolRegistry.requestOpenShizuku) {
        if (ToolRegistry.requestOpenShizuku) {
            onTabSelected(MainTab.Kernel.ordinal)
            currentSubPage = SubPage.NONE
            kotlinx.coroutines.delay(100)
            try {
                val intent = android.content.Intent(context, dev.stellar.hijack.MainActivity::class.java).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {}
            ToolRegistry.requestOpenShizuku = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                // 启用液态玻璃底栏时，隐藏 Material3 导航栏，改由外层浮动底栏接管
                if (!useLiquidGlassBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    MainTab.entries.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = selectedTabIndex == index,
                            onClick = {
                                currentSubPage = SubPage.NONE
                                onTabSelected(index)
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTabIndex == index) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .then(
                        if (useLiquidGlassBar) Modifier.layerBackdrop(barBackdrop) else Modifier
                    )
            ) {
                Crossfade(
                    targetState = selectedTab,
                    animationSpec = tween(durationMillis = 200),
                    label = "tab_transition"
                ) { tab ->
                    when (tab) {
                        MainTab.Protect -> ProtectScreen()
                        MainTab.Scan -> {
                            val ctx = mio.lock.kill.MyApplication.instance
                            ScanScreen(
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
                        MainTab.Kernel -> {
                            if (currentSubPage == SubPage.NONE) {
                                ToolboxScreen(
                                    onOpenKpm = { currentSubPage = SubPage.KPM },
                                    onOpenIapp = { currentSubPage = SubPage.IAPP },
                                    onOpenNcm = { currentSubPage = SubPage.NCM },
                                    onOpenShizuku = {
                                        try {
                                            val intent = android.content.Intent(context, dev.stellar.hijack.MainActivity::class.java).apply {
                                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        } catch (e: Exception) {}
                                    },
                                    onOpenDeviceOwner = {
                                        try {
                                            val intent = android.content.Intent(context, mio.lock.kill.DeviceOwnerActivity::class.java).apply {
                                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            e.printStackTrace()
                                        }
                                    }
                                )
                            } else {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    when (currentSubPage) {
                                        SubPage.KPM -> KernelScreen()
                                        SubPage.IAPP -> IappDecryptScreen()
                                        SubPage.NCM -> NcmDumpScreen()
                                        else -> {}
                                    }

                                    IconButton(
                                        onClick = { currentSubPage = SubPage.NONE },
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(top = 8.dp, start = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "返回",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        MainTab.Settings -> {
                            SettingsScreen(scrollTo = scrollTo, onScrollConsumed = onScrollConsumed)
                        }
                    }
                }
            }
        }

        // 液态玻璃浮动底栏（工具子页面内不显示）
        if (useLiquidGlassBar && currentSubPage == SubPage.NONE) {
            LiquidGlassBottomBar(
                tabs = MainTab.entries.map {
                    FloatingBarTab(
                        label = it.label,
                        selectedIcon = it.selectedIcon,
                        unselectedIcon = it.unselectedIcon
                    )
                },
                currentPage = selectedTabIndex,
                onSelect = { index ->
                    currentSubPage = SubPage.NONE
                    onTabSelected(index)
                },
                backdrop = barBackdrop,
                colors = mio.lock.kill.ui.miuix.liquid.LiquidGlassColors(
                    accent = MaterialTheme.colorScheme.primary,
                    selectedContent = MaterialTheme.colorScheme.onSecondaryContainer,
                    content = MaterialTheme.colorScheme.onSurfaceVariant,
                    container = MaterialTheme.colorScheme.surfaceContainer,
                )
            )
        }
    }
}
