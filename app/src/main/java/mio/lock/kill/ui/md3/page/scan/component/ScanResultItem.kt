package mio.lock.kill.ui.md3.page.scan.component

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.scan.ScanResult

/**
 * 扫描结果卡片。
 *
 * 视觉结构（MD3 列表项）：
 *  - 左侧 5dp 垂直色条，颜色随风险等级变化
 *  - 等级用大号数字徽章，颜色与色条一致
 *  - 展示提供者 QQ
 *  - 病毒介绍直接展开，无需进入详情
 *
 * 颜色全部取自 MaterialTheme.colorScheme，跟随动态取色。
 * 等级同时用文字与数字表达，不单靠颜色传达信息。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ScanResultItem(
    result: ScanResult,
    onDetail: () -> Unit,
    onUninstall: () -> Unit,
    onForceUninstall: () -> Unit,
    onIgnore: () -> Unit,
    onWhitelist: () -> Unit
) {
    val tone = riskColor(result)
    val level = displayLevel(result)
    var expanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {

            // 左侧垂直色条
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(tone)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)
            ) {

                // 顶部：图标 + 名称 + 等级徽章
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppIcon(result.icon)

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = result.appName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = result.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    LevelBadge(tone = tone, level = level, label = riskLabel(result))
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 命中方式
                Text(
                    text = "命中：" + result.matchedSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 逐条展示命中的特征：名称 / 提供者 / 介绍
                result.matchedViruses.forEach { virus ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = virus.virusName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = tone
                        )

                        // 提供者
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "提供者 QQ " +
                                    virus.authorQq.ifBlank { "未知" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (virus.description.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = virus.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter = fadeIn() + expandVertically(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextButton(onClick = onDetail) { Text("详情") }
                        TextButton(onClick = onUninstall) { Text("卸载") }
                        TextButton(
                            onClick = onForceUninstall,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) { Text("强力卸载") }
                        TextButton(onClick = onIgnore) { Text("忽略") }
                        TextButton(onClick = onWhitelist) { Text("加入白名单") }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "收起" else "处理")
                        Icon(
                            imageVector = if (expanded) {
                                Icons.Filled.ExpandLess
                            } else {
                                Icons.Filled.ExpandMore
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 等级徽章。
 *
 * 数字用大号字重，等级名称作为辅助说明，
 * 避免只用颜色传达信息。
 */
@Composable
private fun LevelBadge(tone: Color, level: Int, label: String) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tone.copy(alpha = 0.15f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = level.toString(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            color = tone
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tone
        )
    }
}

/** 界面显示的等级数字 */
private fun displayLevel(result: ScanResult): Int {
    if (result.level > 0) return result.level
    val p = result.suspicionPercent
    return when {
        result.isConfirmedVirus -> 5
        p >= 70 -> 4
        p >= 50 -> 3
        p >= 30 -> 2
        else -> 1
    }
}

/** 等级文案 */
private fun riskLabel(result: ScanResult): String = when (displayLevel(result)) {
    5 -> "极高"
    4 -> "高"
    3 -> "中"
    2 -> "低"
    else -> "提示"
}

/**
 * 等级配色。
 *
 * 全部取自主题色角色，跟随动态取色。
 */
@Composable
private fun riskColor(result: ScanResult): Color = when (displayLevel(result)) {
    5 -> MaterialTheme.colorScheme.error
    4 -> MaterialTheme.colorScheme.error.copy(alpha = 0.82f)
    3 -> MaterialTheme.colorScheme.tertiary
    2 -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.outline
}

@Composable
private fun AppIcon(bitmap: Bitmap?) {
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(12.dp))
        )
    } else {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.size(46.dp)
        ) {}
    }
}
