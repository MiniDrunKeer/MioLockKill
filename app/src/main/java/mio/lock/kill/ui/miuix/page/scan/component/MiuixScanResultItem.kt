package mio.lock.kill.ui.miuix.page.scan.component

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MiuixScanResultItem(
    result: ScanResult,
    onDetail: () -> Unit,
    onUninstall: () -> Unit,
    onForceUninstall: () -> Unit,
    onIgnore: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
    val scoreColor = miuixScoreColor(result.suspicionPercent)

    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(16.dp)
    ) {
        Column {
            // ===== 顶部：图标 + 名称 + 折叠箭头（整行可点）=====
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (result.icon != null) {
                    Image(
                        bitmap = result.icon.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = result.appName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = result.packageName,
                        fontSize = 12.sp,
                        color = colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "折叠" else "展开",
                    tint = colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.size(22.dp)
                )
            }

            // ===== 中间：分数 + 命中摘要（始终显示）=====
            Spacer(Modifier.height(10.dp))

            Text(
                text = if (result.isConfirmedVirus) "确定病毒" else "${result.suspicionPercent}% 疑似",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = scoreColor
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = "命中：${result.matchedSummary}",
                fontSize = 13.sp,
                color = colorScheme.onSurface.copy(alpha = 0.6f)
            )

            // ===== 展开内容：按钮区 =====
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onDetail,
                            minWidth = 0.dp,
                            colors = ButtonDefaults.buttonColors(
                                color = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSurface
                            )
                        ) { Text("详情") }

                        Button(
                            onClick = onUninstall,
                            minWidth = 0.dp,
                            colors = ButtonDefaults.buttonColors(
                                color = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSurface
                            )
                        ) { Text("卸载") }

                        Button(
                            onClick = onForceUninstall,
                            minWidth = 0.dp,
                            colors = ButtonDefaults.buttonColors(
                                color = colorScheme.error,
                                contentColor = colorScheme.onError
                            )
                        ) { Text("强力卸载") }

                        Button(
                            onClick = onIgnore,
                            minWidth = 0.dp,
                            colors = ButtonDefaults.buttonColors(
                                color = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSurface
                            )
                        ) { Text("忽略") }
                    }
                }
            }
        }
    }
}

private fun miuixScoreColor(percent: Int): Color = when {
    percent >= 100 -> Color(0xFFD32F2F)
    percent >= 60 -> Color(0xFFF57C00)
    percent >= 30 -> Color(0xFF1976D2)
    else -> Color(0xFF757575)
}