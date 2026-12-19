package mio.lock.kill.ui.common.onboarding.md3

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mio.lock.kill.ui.common.onboarding.OnboardingStage
import mio.lock.kill.ui.common.onboarding.md3.stage.*

@Composable
fun Md3OnboardingScreen(onFinish: () -> Unit) {
    var stage by remember { mutableStateOf(OnboardingStage.Welcome) }
    var canNext by remember { mutableStateOf(false) }
    var hasWhitelist by remember { mutableStateOf(false) }
    var showWhitelistWarning by remember { mutableStateOf(false) }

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

    // 关键改动：用 Surface 提供背景色，随 MaterialTheme.colorScheme 自动适配深色
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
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
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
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
                    OnboardingStage.Welcome -> Md3WelcomeStage(onCanNext = { canNext = it })
                    OnboardingStage.Permission -> Md3PermissionStage(onCanNext = { canNext = it })
                    OnboardingStage.Whitelist -> Md3WhitelistStage(
                        onCanNext = { canNext = it },
                        onWhitelistChanged = { hasWhitelist = it }
                    )
                    OnboardingStage.RivalApps -> Md3RivalAppsStage(onCanNext = { canNext = it })
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledIconButton(
                    onClick = { prev() },
                    enabled = stage.index > 0,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Filled.ChevronLeft, "上一步")
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp),
                    strokeCap = StrokeCap.Round
                )

                FilledIconButton(
                    onClick = { next() },
                    enabled = canNext,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        if (stage.index == OnboardingStage.TOTAL - 1) Icons.Filled.Check
                        else Icons.Filled.ChevronRight,
                        "下一步"
                    )
                }
            }
        }
    }

    if (showWhitelistWarning) {
        AlertDialog(
            onDismissRequest = { showWhitelistWarning = false },
            title = { Text("真的要跳过吗？") },
            text = {
                Text(
                    "检测到您未添加白名单，全面模式下可能误删全部 App，" +
                    "之前已经出现过这样的案例，是否继续？"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showWhitelistWarning = false
                    stage = OnboardingStage.RivalApps
                }) { Text("继续") }
            },
            dismissButton = {
                TextButton(onClick = { showWhitelistWarning = false }) { Text("去添加") }
            }
        )
    }
}