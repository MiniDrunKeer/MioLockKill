package mio.lock.kill.ui.md3.page.scan.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import mio.lock.kill.core.virus.VirusEntry

// ============================================================
// 贡献者聚合
// ============================================================

/**
 * 按 authorQq 统计规则条数，降序。
 *
 * 与 virusadmin 的 VirusRules.ranking 口径一致。
 * 空 QQ 归到"未知"一组，避免一条条散落。
 */
fun List<VirusEntry>.toContributors(): List<VirusContributor> =
    filter { it.enabled }
        .groupBy { it.authorQq.trim().ifBlank { "" } }
        .map { (qq, list) -> VirusContributor(qq = qq, count = list.size) }
        .sortedWith(
            compareByDescending<VirusContributor> { it.count }
                .thenBy { it.validQq.not() }
                .thenBy { it.qq }
        )

// ============================================================
// 贡献者卡片
// ============================================================

@Composable
fun ContributorCard(
    contributors: List<VirusContributor>,
    totalRules: Int,
    modifier: Modifier = Modifier
) {
    var selected by remember { mutableStateOf<VirusContributor?>(null) }
    val cs = MaterialTheme.colorScheme
    val top = contributors.firstOrNull()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = cs.surfaceContainerLow
    ) {
        Column(Modifier.padding(vertical = 18.dp)) {
            // 标题行：图标 + 标题 + 计数徽章
            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.People,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = cs.primary
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "病毒库贡献者",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(cs.primaryContainer)
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        "${contributors.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onPrimaryContainer
                    )
                }
            }

            if (contributors.isEmpty()) {
                Text(
                    "还没有贡献记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)
                )
            } else {
                // 榜首一句话
                top?.let {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.EmojiEvents,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = cs.primary
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "榜首 ${it.label} · ${it.count} 条 · 共 $totalRules 条规则",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                // 头像墙铺满整宽，视觉上是卡片主体
                VirusContributorWall(
                    contributors = contributors,
                    onSelect = { selected = it },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    "拖动缩放 · 点头像看详情",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    selected?.let { c ->
        ContributorDetailDialog(contributor = c, onDismiss = { selected = null })
    }
}

@Composable
private fun ContributorDetailDialog(
    contributor: VirusContributor,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("贡献详情", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    if (contributor.avatarUrl.isNotBlank()) {
                        AsyncImage(
                            model = contributor.avatarUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(72.dp)
                        )
                    } else {
                        Text(
                            "?",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    if (contributor.validQq) "QQ ${contributor.qq}" else "未知提交者",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${contributor.count} 条",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "病毒规则",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

// ============================================================
// 白名单入口卡片
// ============================================================

@Composable
fun ScanWhitelistCard(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = cs.secondaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(cs.onSecondaryContainer.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.Shield,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = cs.onSecondaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "扫描白名单",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSecondaryContainer
                )
                Text(
                    if (count == 0) "扫描时跳过的应用，与防护白名单独立"
                    else "已跳过 $count 个应用 · 与防护白名单独立",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSecondaryContainer.copy(alpha = 0.7f)
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = cs.onSecondaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
