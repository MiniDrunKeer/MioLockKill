package mio.lock.kill.ui.md3.page.intercept

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mio.lock.kill.MyApplication
import mio.lock.kill.core.guard.InterceptConfig
import mio.lock.kill.core.guard.WhitelistStore
import mio.lock.kill.ui.common.motion.enterFadeUp
import mio.lock.kill.ui.common.motion.pressScale
import mio.lock.kill.ui.common.toast.MioToasterHolder

/**
 * 命令拦截设置页。
 *
 * 结构：全局总开关 → 按类别开关 → 白名单入口 → 规则说明。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InterceptScreen(
    onBack: () -> Unit,
    onOpenWhitelist: () -> Unit
) {
    val context = MyApplication.instance ?: return

    var globalEnabled by remember {
        mutableStateOf(InterceptConfig.isGlobalBlockEnabled(context))
    }
    var categories by remember {
        mutableStateOf(InterceptConfig.enabledCategories(context))
    }
    var expandedInfo by remember { mutableStateOf(false) }

    val switchScale by animateFloatAsState(
        targetValue = if (globalEnabled) 1f else 0.94f,
        label = "switchScale"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("命令拦截") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.Block, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .enterFadeUp(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (globalEnabled) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (globalEnabled) Icons.Filled.Shield else Icons.Filled.Block,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = if (globalEnabled) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (globalEnabled) "拦截已开启" else "拦截已关闭",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (globalEnabled) {
                                    "其他应用无法对本应用执行高危命令"
                                } else {
                                    "所有命令都会放行，仅建议调试时关闭"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = globalEnabled,
                            onCheckedChange = {
                                globalEnabled = it
                                InterceptConfig.setGlobalBlockEnabled(context, it)
                                MioToasterHolder.info(if (it) "已开启命令拦截" else "已关闭命令拦截")
                            },
                            modifier = Modifier.scale(switchScale)
                        )
                    }
                }
            }

            item {
                Text(
                    text = "拦截类别",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp)
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column {
                        InterceptConfig.Category.entries.forEachIndexed { index, category ->
                            val checked = categories.contains(category.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (checked) {
                                        Icons.Filled.CheckCircle
                                    } else {
                                        Icons.Filled.Block
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (checked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    }
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = category.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = checked,
                                    onCheckedChange = { on ->
                                        InterceptConfig.setCategoryEnabled(context, category, on)
                                        categories = InterceptConfig.enabledCategories(context)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .enterFadeUp(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "白名单",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = remember { WhitelistStore.load(context).size.toString() },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "白名单内的应用不会被拦截，也不会被防护处置。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        FilledTonalButton(onClick = onOpenWhitelist) {
                            Text("管理白名单")
                        }
                    }
                }
            }

            item {
                TextButton(
                    onClick = { expandedInfo = !expandedInfo },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (expandedInfo) "收起说明" else "拦截规则说明")
                }
                AnimatedVisibility(
                    visible = expandedInfo,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = "放行条件：全局关闭、目标在白名单内、或该应用单独关闭了拦截。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "拦截事件会写入守护日志，并弹出系统通知。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
