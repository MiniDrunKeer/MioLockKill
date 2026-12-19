package mio.lock.kill.ui.md3.page.deviceowner

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Bootloader 未解锁警告。
 *
 * 设计说明：
 *  - 这是一个"防误触"门槛，不是普通提示。确认按钮在 5 秒内不可用，
 *    强制用户读完风险说明；退出按钮始终可点，不阻拦用户离开。
 *  - 关键术语用 MD3 语义色强调：error 表示可能导致变砖的后果，
 *    tertiary 表示"隐藏属性"这类需要用户自行确认的例外情况。
 */
@Composable
fun BootloaderWarningDialog(
    state: BootloaderCheck.State,
    evidence: List<String>,
    onProceed: () -> Unit,
    onExit: () -> Unit
) {
    val countdownSeconds = 5
    var left by remember { mutableIntStateOf(countdownSeconds) }

    LaunchedEffect(Unit) {
        while (left > 0) {
            kotlinx.coroutines.delay(1000)
            left--
        }
    }

    val progress by animateFloatAsState(
        targetValue = (countdownSeconds - left).toFloat() / countdownSeconds,
        animationSpec = tween(durationMillis = 800, easing = LinearEasing),
        label = "bootloaderCountdown"
    )

    val isUnknown = state == BootloaderCheck.State.UNKNOWN

    AlertDialog(
        onDismissRequest = { /* 不允许点外部关闭，必须明确选择 */ },
        icon = {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Warning, null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        },
        title = {
            Text(
                if (isUnknown) "无法确认 Bootloader 状态" else "Bootloader 未解锁",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // ---------- 结论 ----------
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Default.Error, null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "继续操作可能导致设备永久性损坏",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (isUnknown)
                                    "未能读取到有效的 Bootloader 锁定状态，可能被属性隐藏模块改写。" +
                                        "请在继续前自行确认设备已解锁。"
                                else
                                    "检测到当前设备仍处于 Bootloader 锁定状态。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                // ---------- 原因说明 ----------
                Text(
                    "为什么需要解锁",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "KPM 内核模块需要向运行中的内核注入 hook 并修改内核态内存。这类操作依赖" +
                        "对 boot / kernel 分区的写入权限，而该权限在 Bootloader 锁定状态下被" +
                        "安全启动（AVB）与 dm-verity 严格禁止。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider()

                Text(
                    "未解锁强行操作的后果",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error
                )
                listOf(
                    "完整性校验失败，设备拒绝启动（变砖）",
                    "关键分区写入后无法回滚，需返厂或线刷恢复",
                    "部分机型会触发硬件级熔断，不可修复",
                ).forEach { item ->
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            "•",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            item,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // ---------- 例外情况 ----------
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Default.Info, null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "已解锁但开启了状态隐藏？",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "若你使用了 Shamiko、HMA 等属性隐藏方案伪装 Bootloader 状态，" +
                                    "本检测会被误导。这种情况下请忽略本提示，" +
                                    "并点击下方「已确认已解锁」继续。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                // ---------- 判断依据 ----------
                Text(
                    "检测依据",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (evidence.isEmpty()) {
                            Text(
                                "所有属性均无法读取",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace
                            )
                        } else {
                            evidence.forEach {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                if (left > 0) {
                    Text(
                        "请阅读以上说明，${left} 秒后方可继续",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onProceed,
                enabled = left <= 0,
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Icon(
                    if (left <= 0) Icons.Default.CheckCircle else Icons.Default.Lock,
                    null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (left > 0) "请稍候 ($left)" else "已确认已解锁，继续")
            }
        },
        dismissButton = {
            TextButton(onClick = onExit) {
                Text("退出")
            }
        }
    )
}
