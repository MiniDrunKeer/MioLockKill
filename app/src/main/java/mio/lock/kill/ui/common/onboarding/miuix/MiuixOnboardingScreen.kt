package mio.lock.kill.ui.common.onboarding.miuix

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.onboarding.OnboardingStage
import mio.lock.kill.ui.common.onboarding.miuix.stage.*
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixOnboardingScreen(onFinish: () -> Unit) {
    var stage by remember { mutableStateOf(OnboardingStage.Welcome) }
    var canNext by remember { mutableStateOf(false) }
    var hasWhitelist by remember { mutableStateOf(false) }
    var showWhitelistWarning by remember { mutableStateOf(false) }
    val colorScheme = MiuixTheme.colorScheme

    val progress by animateFloatAsState(
        targetValue = (stage.index + 1f) / OnboardingStage.TOTAL,
        animationSpec = tween(400),
        label = "progress"
    )

    fun next() {
        if (stage == OnboardingStage.Whitelist && !hasWhitelist) {
            showWhitelistWarning = true
            return
        }
        if (stage.index < OnboardingStage.TOTAL - 1) {
            stage = OnboardingStage.entries[stage.index + 1]
        } else {
            onFinish()
        }
    }

    fun prev() {
        if (stage.index > 0) stage = OnboardingStage.entries[stage.index - 1]
    }

    // 关键改动：用 Miuix 的 Surface 提供背景色，随 MiuixTheme.colorScheme 自动适配深色
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Text(
                    "${stage.index + 1}/${OnboardingStage.TOTAL} · ${stage.title}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.primary
                )
            }

            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    if (targetState.index > initialState.index) {
                        (slideInHorizontally(tween(300)) { it } + fadeIn(tween(300)))
                            .togetherWith(slideOutHorizontally(tween(300)) { -it } + fadeOut(tween(300)))
                    } else {
                        (slideInHorizontally(tween(300)) { -it } + fadeIn(tween(300)))
                            .togetherWith(slideOutHorizontally(tween(300)) { it } + fadeOut(tween(300)))
                    }
                },
                modifier = Modifier.weight(1f),
                label = "stage"
            ) { s ->
                when (s) {
                    OnboardingStage.Welcome -> MiuixWelcomeStage(onCanNext = { canNext = it })
                    OnboardingStage.Permission -> MiuixPermissionStage(onCanNext = { canNext = it })
                    OnboardingStage.Whitelist -> MiuixWhitelistStage(
                        onCanNext = { canNext = it },
                        onWhitelistChanged = { hasWhitelist = it }
                    )
                    OnboardingStage.RivalApps -> MiuixRivalAppsStage(onCanNext = { canNext = it })
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "←",
                    onClick = { prev() },
                    modifier = Modifier.size(48.dp),
                    minWidth = 0.dp,
                    enabled = stage.index > 0
                )

                LinearProgressIndicator(
                    progress = progress,
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                )

                Button(
                    onClick = { next() },
                    modifier = Modifier.size(48.dp),
                    minWidth = 0.dp,
                    enabled = canNext
                ) {
                    Text(if (stage.index == OnboardingStage.TOTAL - 1) "✓" else "→")
                }
            }
        }
    }

    if (showWhitelistWarning) {
        WindowDialog(
            show = true,
            title = "真的要跳过吗？",
            onDismissRequest = { showWhitelistWarning = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "检测到您未添加白名单，全面模式下可能误删全部 App，" +
                    "之前已经出现过这样的案例，是否继续？",
                    fontSize = 14.sp
                )
                Button(
                    onClick = {
                        showWhitelistWarning = false
                        stage = OnboardingStage.RivalApps
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                ) { Text("继续") }
                TextButton(
                    text = "去添加",
                    onClick = { showWhitelistWarning = false },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                )
            }
        }
    }
}