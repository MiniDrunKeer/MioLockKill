package mio.lock.kill.ui.common.root

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mio.lock.kill.SoundKeyListener
import mio.lock.kill.ui.MiuixThemeManager
import mio.lock.kill.ui.UiStyle
import mio.lock.kill.ui.common.theme.AppThemeWrapper
import mio.lock.kill.ui.common.viewmodel.update.NoticeViewModel
import mio.lock.kill.ui.common.viewmodel.update.UpdateViewModel
import mio.lock.kill.ui.md3.MainScaffold
import mio.lock.kill.ui.md3.MainTab
import mio.lock.kill.ui.md3.page.toolbox.ToolRegistry
import mio.lock.kill.ui.md3.page.update.component.AnnouncementDialog
import mio.lock.kill.ui.common.dialog.MioAnnouncementDialog
import mio.lock.kill.ui.common.dialog.MioUpdateDialog
import mio.lock.kill.ui.common.dialog.MioSponsorPromptDialog
import mio.lock.kill.ui.miuix.page.update.component.MiuixAnnouncementDialog
import mio.lock.kill.ui.md3.page.update.component.UpdateDialog
import mio.lock.kill.ui.miuix.page.update.component.MiuixUpdateDialog
import mio.lock.kill.ui.miuix.MiuixMainScaffold
import mio.lock.kill.ui.miuix.MiuixMainTab
import mio.lock.kill.ui.miuix.rememberMainPagerState

const val ACTION_GOTO_SETTINGS = "mio.lock.kill.action.GOTO_SETTINGS"
const val EXTRA_SCROLL_TO = "scroll_to"

/** 桌面快捷方式直达工具时使用 */
const val ACTION_GOTO_TOOL = "mio.lock.kill.action.GOTO_TOOL"
const val EXTRA_TOOL_ID = "tool_id"

@Composable
fun AppRoot(
    soundKeyListener: SoundKeyListener
) {
    val uiStyle by MiuixThemeManager.uiStyle.collectAsState()
    val context = LocalContext.current

    // Miuix 界面暂停开放：若此前停留在 Miuix，自动回到 md3
    LaunchedEffect(uiStyle) {
        if (uiStyle == UiStyle.MIUIX) {
            MiuixThemeManager.setUiStyle(UiStyle.MD3)
        }
    }

    var selectedTabIndexRaw by rememberSaveable { mutableStateOf(0) }
    var md3ScrollTo by rememberSaveable { mutableStateOf<String?>(null) }

    // ===== 更新 / 公告 =====
    val updateVm: UpdateViewModel = viewModel()
    val noticeVm: NoticeViewModel = viewModel()
    val updateState by updateVm.uiState.collectAsStateWithLifecycle()
    val noticeState by noticeVm.uiState.collectAsStateWithLifecycle()

    // ===== 首次赞助提示（只弹一次） =====
    var showSponsorPrompt by remember {
        mutableStateOf(mio.lock.kill.core.app.SponsorPromptStore.shouldShow(context))
    }

    var showSponsorQr by remember { mutableStateOf(false) }
    var showSponsorList by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        updateVm.check(manual = false)
        noticeVm.check()
    }

    // 监听广播：切到设置 Tab
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val scrollTo = intent?.getStringExtra(EXTRA_SCROLL_TO)
                md3ScrollTo = scrollTo
                val targetIndex = when (uiStyle) {
                    UiStyle.MD3 -> MainTab.Settings.ordinal
                    UiStyle.MIUIX -> MiuixMainTab.SETTINGS.ordinal
                }
                selectedTabIndexRaw = targetIndex
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(ACTION_GOTO_SETTINGS),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            try { context.unregisterReceiver(receiver) } catch (_: Throwable) {}
        }
    }

    /**
     * 桌面快捷方式直达工具。
     *
     * ★ 修复“快捷方式只打开软件、不跳转对应界面”：
     * 之前只写入了 ToolRegistry.pendingToolId，但没有任何地方把底部 Tab
     * 切到“工具”，界面仍停在标签 0（防护页），因此看起来就是“只是打开了软件”。
     * 这里监听广播 + 启动时兜底读取，先把 Tab 切到工具页，再交给工具页消费。
     */
    DisposableEffect(Unit) {
        fun goToTool(toolId: String?) {
            if (toolId.isNullOrBlank()) return
            when (uiStyle) {
                UiStyle.MD3 -> {
                    // MD3 有独立工具页：切过去，由工具页消费 pendingToolId
                    ToolRegistry.pendingToolId = toolId
                    selectedTabIndexRaw = MainTab.Kernel.ordinal
                }
                UiStyle.MIUIX -> {
                    // Miuix 主题没有工具箱页，直接执行对应工具动作，避免“只打开软件”
                    selectedTabIndexRaw = MiuixMainTab.PROTECT.ordinal
                    ToolRegistry.openTool(toolId)
                }
            }
        }

        // 冷启动兜底：MainActivity 在 onCreate 里暂存了快捷方式带来的工具 id
        goToTool(ToolRegistry.pendingToolId)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                goToTool(intent?.getStringExtra(EXTRA_TOOL_ID))
            }
        }
        androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(context)
            .registerReceiver(receiver, IntentFilter(ACTION_GOTO_TOOL))
        onDispose {
            try {
                androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(context)
                    .unregisterReceiver(receiver)
            } catch (_: Throwable) {}
        }
    }

    AppThemeWrapper {
        when (uiStyle) {
            UiStyle.MD3 -> {
                val maxIndex = MainTab.entries.lastIndex
                val selectedTabIndex = selectedTabIndexRaw.coerceIn(0, maxIndex)

                MainScaffold(
                    soundKeyListener = soundKeyListener,
                    selectedTabIndex = selectedTabIndex,
                    onTabSelected = { selectedTabIndexRaw = it },
                    scrollTo = md3ScrollTo,
                    onScrollConsumed = { md3ScrollTo = null }
                )
            }

            UiStyle.MIUIX -> {
                val maxIndex = MiuixMainTab.entries.lastIndex
                val selectedTabIndex = selectedTabIndexRaw.coerceIn(0, maxIndex)

                val mainPagerState = rememberMainPagerState(
                    initialPage = selectedTabIndex,
                    pageCount = MiuixMainTab.entries.size
                )

                MiuixMainScaffold(
                    soundKeyListener = soundKeyListener,
                    selectedTabIndex = selectedTabIndex,
                    onTabSelected = { selectedTabIndexRaw = it },
                    mainPagerState = mainPagerState,
                    scrollTo = md3ScrollTo,
                    onScrollConsumed = { md3ScrollTo = null }
                )
            }
        }

        // ===== 更新优先，更新存在时不弹公告 =====
        if (updateState.hasUpdate && updateState.info != null) {
            if (uiStyle == UiStyle.MIUIX) {
                MiuixUpdateDialog(
                    info = updateState.info!!,
                    onDismiss = { updateVm.dismiss() }
                )
            } else {
                val info = updateState.info!!
                MioUpdateDialog(
                    version = info.version,
                    updateLog = info.updateLog,
                    onDismiss = { updateVm.dismiss() },
                    onUpdate = {
                        updateVm.dismiss()
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(info.downloadUrl)
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }
        } else if (noticeState.show && noticeState.content != null) {
            if (uiStyle == UiStyle.MIUIX) {
                MiuixAnnouncementDialog(
                    content = noticeState.content!!,
                    onDismiss = { noticeVm.markRead() }
                )
            } else {
                MioAnnouncementDialog(
                    title = "公告",
                    content = noticeState.content!!,
                    onDismiss = { noticeVm.markRead() }
                )
            }
        }

        // ===== 首次启动的赞助提示 =====
        if (showSponsorPrompt) {
            MioSponsorPromptDialog(
                onDismiss = {
                    showSponsorPrompt = false
                    mio.lock.kill.core.app.SponsorPromptStore.markShown(context)
                },
                onSponsor = {
                    showSponsorPrompt = false
                    mio.lock.kill.core.app.SponsorPromptStore.markShown(context)
                    showSponsorQr = true
                },
                onViewSponsors = {
                    showSponsorPrompt = false
                    mio.lock.kill.core.app.SponsorPromptStore.markShown(context)
                    showSponsorList = true
                }
            )
        }

        // ===== 赞助码弹窗（assets/sponsor_qr.png）=====
        if (showSponsorQr) {
            mio.lock.kill.sponsor.SponsorDialog(onDismiss = { showSponsorQr = false })
        }

        // ===== 赞助者名单 =====
        if (showSponsorList) {
            mio.lock.kill.sponsor.SponsorListDialog(onDismiss = { showSponsorList = false })
        }
    }
}
