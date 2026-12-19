package mio.lock.kill.ui.common.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.motion.MioMotion
import mio.lock.kill.ui.common.motion.rememberBreathingAlpha

/**
 * 状态语义。
 */
enum class MioStatus {
    /** 正常 / 已启用 */
    GOOD,

    /** 警告 / 待处理 */
    WARN,

    /** 错误 / 已失效 */
    BAD,

    /** 中性 / 未启用 */
    IDLE
}

@Composable
private fun MioStatus.containerColor() = when (this) {
    MioStatus.GOOD -> MaterialTheme.colorScheme.primaryContainer
    MioStatus.WARN -> MaterialTheme.colorScheme.tertiaryContainer
    MioStatus.BAD -> MaterialTheme.colorScheme.errorContainer
    MioStatus.IDLE -> MaterialTheme.colorScheme.surfaceContainerHighest
}

@Composable
private fun MioStatus.onContainerColor() = when (this) {
    MioStatus.GOOD -> MaterialTheme.colorScheme.onPrimaryContainer
    MioStatus.WARN -> MaterialTheme.colorScheme.onTertiaryContainer
    MioStatus.BAD -> MaterialTheme.colorScheme.onErrorContainer
    MioStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun MioStatus.icon(): ImageVector = when (this) {
    MioStatus.GOOD -> Icons.Outlined.CheckCircle
    MioStatus.WARN -> Icons.Outlined.WarningAmber
    MioStatus.BAD -> Icons.Outlined.ErrorOutline
    MioStatus.IDLE -> Icons.Outlined.Info
}

/**
 * 状态指示点。
 *
 * GOOD 状态带呼吸动画，让"正在工作"这件事可感知。
 */
@Composable
fun MioStatusDot(
    status: MioStatus,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 8.dp
) {
    val alpha = rememberBreathingAlpha(
        min = 0.5f,
        max = 1f,
        enabled = status == MioStatus.GOOD
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                when (status) {
                    MioStatus.GOOD -> MaterialTheme.colorScheme.primary
                    MioStatus.WARN -> MaterialTheme.colorScheme.tertiary
                    MioStatus.BAD -> MaterialTheme.colorScheme.error
                    MioStatus.IDLE -> MaterialTheme.colorScheme.outline
                }
            )
    )
}

/**
 * 主状态卡片。
 *
 * 用于各页面顶部展示核心状态，包含图标、标题、副标题与右侧操作。
 */
@Composable
fun MioStatusCard(
    status: MioStatus,
    title: String,
    subtitle: String? = null,
    icon: ImageVector = status.icon(),
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = status.containerColor()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(status.onContainerColor().copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = status.onContainerColor()
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = status.onContainerColor()
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = status.onContainerColor().copy(alpha = 0.75f)
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
    }
}

/**
 * 指标块：标题 + 数值 + 单位。
 *
 * 数值变化带平滑动画，避免直接跳变。
 */
@Composable
fun MioStatBlock(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    status: MioStatus = MioStatus.IDLE,
    icon: ImageVector? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            AnimatedContent(
                targetState = value,
                transitionSpec = { fadeIn(MioMotion.fast()) togetherWith fadeOut(MioMotion.fast()) },
                label = "statValue"
            ) { v ->
                Text(
                    text = v,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (status == MioStatus.IDLE)
                        MaterialTheme.colorScheme.onSurface
                    else status.onContainerColor()
                )
            }
        }
    }
}

/**
 * 分组容器：标题 + 内容。
 *
 * 统一各页面的分组样式，替代散落的 Card。
 */
@Composable
fun MioSection(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

/**
 * 空状态占位。
 */
@Composable
fun MioEmptyState(
    icon: ImageVector,
    title: String,
    description: String? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (description != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

/**
 * 信息条目：图标 + 标题 + 副标题 + 尾部内容。
 */
@Composable
fun MioInfoRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}
