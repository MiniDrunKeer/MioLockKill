@file:OptIn(ExperimentalStdlibApi::class)

package mio.lock.kill.ui.md3.page.setting

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import mio.lock.kill.core.guard.SelfProtectionManager
import mio.lock.kill.ui.common.toast.MioToasterHolder
import mio.lock.kill.ui.md3.page.log.LogScreen
import mio.lock.kill.ui.md3.page.protect.component.QQGroupDialog
import mio.lock.kill.ui.md3.page.setting.component.ItemPosition
import mio.lock.kill.ui.md3.page.setting.component.MonetSeedColorDialog
import mio.lock.kill.ui.md3.page.setting.component.SettingsGroup
import mio.lock.kill.ui.md3.page.setting.component.SettingsItem
import mio.lock.kill.ui.md3.page.setting.component.SettingsSwitchItem
import mio.lock.kill.ui.md3.page.setting.section.AboutSection
import mio.lock.kill.ui.md3.page.setting.section.AppearanceSection
import mio.lock.kill.ui.md3.page.setting.section.KeepAliveSection
import mio.lock.kill.ui.md3.page.setting.section.PackageSection
import mio.lock.kill.ui.md3.page.setting.section.SponsorSection
import mio.lock.kill.ui.md3.page.setting.section.ToolsSection
import mio.lock.kill.ui.md3.page.backup.BackupActivity

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    scrollTo: String? = null,
    onScrollConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    var selfProtectionEnabled by remember {
        mutableStateOf(SelfProtectionManager.isEnabled(context))
    }
    val scrollState = rememberScrollState()

    var showSeedColorDialog by remember { mutableStateOf(false) }
    var showSponsorDialog by remember { mutableStateOf(false) }
    var showSponsorListDialog by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }
    var showQQGroupDialog by remember { mutableStateOf(false) }
    var showIntercept by remember { mutableStateOf(false) }
    var showVirusLib by remember { mutableStateOf(false) }
    var showNotice by remember { mutableStateOf(false) }
    var showInterceptWhitelist by remember { mutableStateOf(false) }

    var keepAliveY by remember { mutableIntStateOf(-1) }
    var highlight by remember { mutableStateOf(false) }

    LaunchedEffect(scrollTo) {
        if (scrollTo == "keep_alive" && keepAliveY > 0) {
            scrollState.animateScrollTo(keepAliveY)
            highlight = true
            delay(1500L)
            highlight = false
            onScrollConsumed()
        }
    }

    // ---- Dialog 渲染 ----
    if (showSeedColorDialog) {
        val currentColorInt = mio.lock.kill.ui.ThemeManager.settings.value.monetSeedColor
        MonetSeedColorDialog(
            currentColor = androidx.compose.ui.graphics.Color(currentColorInt),
            onDismiss = { showSeedColorDialog = false },
            onConfirm = { color ->
                mio.lock.kill.ui.ThemeManager.setMonetSeedColor(color.toArgb())
                showSeedColorDialog = false
            }
        )
    }

    if (showSponsorDialog) {
        mio.lock.kill.sponsor.SponsorDialog(onDismiss = { showSponsorDialog = false })
    }
    if (showSponsorListDialog) {
        mio.lock.kill.sponsor.SponsorListDialog(onDismiss = { showSponsorListDialog = false })
    }

    if (showLogDialog) {
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            title = { Text("运行日志") },
            text = {
                Box(modifier = Modifier.fillMaxWidth().height(500.dp)) {
                    LogScreen(onClose = { showLogDialog = false })
                }
            },
            confirmButton = {
                TextButton(onClick = { showLogDialog = false }) { Text("关闭") }
            }
        )
    }

    if (showIntercept) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showIntercept = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 24.dp)
            ) {
                if (showInterceptWhitelist) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        mio.lock.kill.ui.md3.page.whitelist.WhitelistScreen(
                            modifier = Modifier.fillMaxSize()
                        )
                        TextButton(
                            onClick = { showInterceptWhitelist = false },
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Text("返回")
                        }
                    }
                } else {
                    mio.lock.kill.ui.md3.page.intercept.InterceptScreen(
                        onBack = { showIntercept = false },
                        onOpenWhitelist = { showInterceptWhitelist = true }
                    )
                }
            }
        }
    }

    if (showVirusLib) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showVirusLib = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 12.dp, vertical = 24.dp)
            ) {
                mio.lock.kill.ui.md3.page.virus.VirusLibScreen(onBack = { showVirusLib = false })
            }
        }
    }

    if (showNotice) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showNotice = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 12.dp, vertical = 24.dp)
            ) {
                mio.lock.kill.ui.md3.page.notice.NoticeScreen(onBack = { showNotice = false })
            }
        }
    }

    if (showQQGroupDialog) {
        QQGroupDialog(onDismiss = { showQQGroupDialog = false })
    }

    // ---- 页面主体：按「外观 → 防护 → 增强 → 工具 → 支持」分组 ----
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(bottom = 32.dp)
    ) {
        // 1. 外观
        AppearanceSection(
            onPickSeedColor = { showSeedColorDialog = true },
            onToast = { msg -> MioToasterHolder.info(msg) }
        )

        // 2. 包名管理
        PackageSection()

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    keepAliveY = coords.positionInParent().y.toInt()
                }
        ) {
            KeepAliveSection(highlight = highlight)
        }

        // 3. 应用管理
        SettingsGroup(title = "高级") {
            SettingsItem(
                icon = Icons.Outlined.Apps,
                title = "应用管理",
                description = "冻结、挂起、隐藏、删除、一键恢复",
                position = ItemPosition.Single,
                onClick = {
                    context.startActivity(
                        android.content.Intent(
                            context,
                            mio.lock.kill.ui.md3.page.appmanage.AppManageActivity::class.java
                        )
                    )
                }
            )
        }
        // 4. 工具
        ToolsSection(
            onOpenLog = { showLogDialog = true },
            onOpenBackup = { mio.lock.kill.ui.md3.page.backup.BackupActivity.start(context) },
        )

        // 5. 支持与关于
        SponsorSection(
            onOpenDialog = { showSponsorDialog = true },
            onOpenList = { showSponsorListDialog = true }
        )

        AboutSection(onJoinQQ = { showQQGroupDialog = true })
    }
}
