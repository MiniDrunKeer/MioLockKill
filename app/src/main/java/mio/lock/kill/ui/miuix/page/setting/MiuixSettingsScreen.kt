@file:OptIn(ExperimentalStdlibApi::class)

package mio.lock.kill.ui.miuix.page.setting
import mio.lock.kill.ui.common.toast.MioToasterHolder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.MyApplication
import mio.lock.kill.core.guard.SelfProtectionManager
import mio.lock.kill.ui.ThemeManager
import mio.lock.kill.ui.common.viewmodel.setting.TriggerConfigStore
import mio.lock.kill.ui.miuix.page.log.MiuixLogScreen
import mio.lock.kill.ui.miuix.page.setting.component.MiuixAboutSection
import mio.lock.kill.ui.miuix.page.setting.component.MiuixAppearanceSection
import mio.lock.kill.ui.miuix.page.setting.component.MiuixBlockEffectPickerDialog
import mio.lock.kill.ui.miuix.page.setting.component.MiuixCardClickable
import mio.lock.kill.ui.miuix.page.setting.component.MiuixEffectSection
import mio.lock.kill.ui.miuix.page.setting.component.MiuixKeepAliveSection
import mio.lock.kill.ui.miuix.page.setting.component.MiuixMonetSeedColorDialog
import mio.lock.kill.ui.miuix.page.setting.component.MiuixPackageSection
import mio.lock.kill.ui.miuix.page.setting.component.MiuixProtectionSection
import mio.lock.kill.ui.miuix.page.setting.component.MiuixQQGroupDialog
import mio.lock.kill.ui.miuix.page.setting.component.MiuixSponsorSection
import mio.lock.kill.ui.miuix.page.setting.component.MiuixSwitchRow
import mio.lock.kill.ui.miuix.page.setting.component.MiuixToolsSection
import mio.lock.kill.ui.md3.page.backup.BackupActivity
import mio.lock.kill.ui.miuix.page.setting.component.MiuixTriggerConfigDialog
import mio.lock.kill.ui.miuix.page.setting.component.MiuixTriggerSection
import mio.lock.kill.sponsor.SponsorDialog
import mio.lock.kill.sponsor.SponsorListDialog
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixSettingsScreen(
    modifier: Modifier = Modifier,
    scrollTo: String? = null,
    onScrollConsumed: () -> Unit = {}
) {
    val context = MyApplication.instance ?: return
    val localContext = LocalContext.current

    var selfProtectionEnabled by remember {
        mutableStateOf(SelfProtectionManager.isEnabled(localContext))
    }

    var showSeedColorDialog by remember { mutableStateOf(false) }
    var pendingSeedColor by remember { mutableStateOf<Color?>(null) }
    var showEffectPicker by remember { mutableStateOf(false) }
    var editingNormal by remember { mutableStateOf(false) }
    var editingFull by remember { mutableStateOf(false) }
    var showSponsorDialog by remember { mutableStateOf(false) }
    var showSponsorListDialog by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }
    var showQQGroupDialog by remember { mutableStateOf(false) }

    var normalTrigger by remember { mutableStateOf(TriggerConfigStore.loadNormal(context)) }
    var fullTrigger by remember { mutableStateOf(TriggerConfigStore.loadFull(context)) }

    var highlightKeepAlive by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val keepAliveGroupIndex = 11

    LaunchedEffect(scrollTo) {
        if (scrollTo == "keep_alive") {
            listState.animateScrollToItem(keepAliveGroupIndex)
            highlightKeepAlive = true
            delay(1500L)
            highlightKeepAlive = false
            onScrollConsumed()
        }
    }

    // ---- Dialog 渲染 ----
    if (showSeedColorDialog) {
        val currentColorInt = ThemeManager.settings.value.monetSeedColor
        val initColor = pendingSeedColor ?: Color(
            if (currentColorInt != 0) currentColorInt else 0xFF6750A4.toInt()
        )
        MiuixMonetSeedColorDialog(
            currentColor = initColor,
            onDismiss = {
                showSeedColorDialog = false
                pendingSeedColor = null
            },
            onConfirm = { color ->
                ThemeManager.setMonetSeedColor(color.toArgb())
                showSeedColorDialog = false
                pendingSeedColor = null
            }
        )
    }

    if (showEffectPicker) {
        MiuixBlockEffectPickerDialog(onDismiss = { showEffectPicker = false })
    }

    if (editingNormal) {
        MiuixTriggerConfigDialog(
            title = "普通模式触发方式",
            initial = normalTrigger,
            isFull = false,
            onDismiss = { editingNormal = false },
            onConfirm = { cfg ->
                normalTrigger = cfg
                TriggerConfigStore.saveNormal(context, cfg)
                MyAccessibilityService.getInstance()?.reloadTriggerConfigs()
                editingNormal = false
            }
        )
    }
    if (editingFull) {
        MiuixTriggerConfigDialog(
            title = "全面模式触发方式",
            initial = fullTrigger,
            isFull = true,
            onDismiss = { editingFull = false },
            onConfirm = { cfg ->
                fullTrigger = cfg
                TriggerConfigStore.saveFull(context, cfg)
                MyAccessibilityService.getInstance()?.reloadTriggerConfigs()
                editingFull = false
            }
        )
    }

    if (showSponsorDialog) {
        SponsorDialog(onDismiss = { showSponsorDialog = false })
    }
    if (showSponsorListDialog) {
        SponsorListDialog(onDismiss = { showSponsorListDialog = false })
    }

    if (showLogDialog) {
        WindowDialog(
            show = showLogDialog,
            title = "运行日志",
            onDismissRequest = { showLogDialog = false }
        ) {
            MiuixLogScreen(onClose = { showLogDialog = false })
        }
    }

    if (showQQGroupDialog) {
        MiuixQQGroupDialog(onDismiss = { showQQGroupDialog = false })
    }

    val scrollBehavior = MiuixScrollBehavior()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = "设置",
                scrollBehavior = scrollBehavior
            )
        }
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = paddingValues.calculateTopPadding(),
                bottom = paddingValues.calculateBottomPadding()
            ),
            overscrollEffect = null
        ) {
            item { Spacer(Modifier.size(24.dp)) }

            // ---- 外观 ----
            item { SmallTitle("外观", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
            item {
                MiuixAppearanceSection(
                    onPickSeedColor = { color ->
                        pendingSeedColor = color
                        showSeedColorDialog = true
                    }
                )
            }

            // ---- Miuix 特效 ----
            item { SmallTitle("Miuix 特效", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
            item { MiuixEffectSection() }

            // ---- 触发方式 ----
            item { SmallTitle("触发方式", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
            item {
                MiuixTriggerSection(
                    normalTrigger = normalTrigger,
                    fullTrigger = fullTrigger,
                    onEditNormal = { editingNormal = true },
                    onEditFull = { editingFull = true }
                )
            }

            // ---- 基础防护 ----
            item { SmallTitle("基础防护", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
            item {
                MiuixProtectionSection(
                    showEffectPicker = showEffectPicker,
                    onEffectPickerChange = { showEffectPicker = it }
                )
            }

            // ---- 包名管理 ----
            item { SmallTitle("包名管理", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
            item { MiuixPackageSection() }

            // ---- 保活功能 ----
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .background(
                            color = if (highlightKeepAlive) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent,
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(vertical = 8.dp)
                ) {
                    Column {
                        SmallTitle(
                            "保活功能",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        MiuixKeepAliveSection()
                    }
                }
            }

            // ---- 工具 ----
            item { SmallTitle("工具", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
            item {
                MiuixToolsSection(
                    onOpenLog = { showLogDialog = true },
                    onOpenBackup = { context.startActivity(android.content.Intent(context, mio.lock.kill.ui.md3.page.backup.BackupActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) },
                )
            }

            // ---- 应用管理 ----
            item { SmallTitle("应用管理", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
            item {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 24.dp),
                    insideMargin = PaddingValues(0.dp)
                ) {
                    MiuixCardClickable(
                        icon = Icons.Outlined.Apps,
                        title = "应用管理",
                        summary = "冻结 / 挂起 / 隐藏 / 删除 / 一键恢复",
                        onClick = {
                            localContext.startActivity(
                                android.content.Intent(
                                    localContext,
                                    mio.lock.kill.ui.md3.page.appmanage.AppManageActivity::class.java
                                )
                            )
                        }
                    )
                }
            }

            // ---- 安全 ----
            item { SmallTitle("安全", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
            item {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 24.dp),
                    insideMargin = PaddingValues(0.dp)
                ) {
                    MiuixSwitchRow(
                        icon = Icons.Outlined.Security,
                        title = "自保",
                        description = "防止本应用被卸载 / 冻结 / 挂起",
                        checked = selfProtectionEnabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                SelfProtectionManager.enable(localContext) { ok ->
                                    selfProtectionEnabled = ok
                                    MioToasterHolder.error(if (ok) "已开启自保" else "开启失败")
                                }
                            } else {
                                SelfProtectionManager.disable(localContext) { _ ->
                                    selfProtectionEnabled = false
                                }
                            }
                        }
                    )
                }
            }

            // ---- 赞助 ----
            item { SmallTitle("赞助", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
            item {
                MiuixSponsorSection(
                    onOpenDialog = { showSponsorDialog = true },
                    onOpenList = { showSponsorListDialog = true }
                )
            }

            // ---- 关于 ----
            item { SmallTitle("关于", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
            item {
                MiuixAboutSection(
                    onJoinQQ = { showQQGroupDialog = true }
                )
            }

            item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}
