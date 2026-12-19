package mio.lock.kill.ui.md3.page.protect.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 页面顶部栏。
 *
 * 左侧软件名 + 版本，右侧四个功能入口（通知 / 更新 / 公告 / 反馈）。
 * 做成紧凑的单行，不占额外垂直空间。
 *
 * 入口收进小圆按钮里，有未读时右上角带红点。
 */
@Composable
fun ProtectTopBar(
    appName: String,
    version: String,
    updateDot: Boolean,
    noticeDot: Boolean,
    onOpenNotices: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenAnnouncement: () -> Unit,
    onOpenFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // ---- 左：图标 + 名称 ----
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(cs.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                appName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                version,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = cs.onSurfaceVariant
            )
        }

        // ---- 右：三个入口 ----
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TopAction(
                icon = Icons.Outlined.Notifications,
                label = "通知",
                dot = noticeDot,
                onClick = onOpenNotices
            )
            TopAction(
                icon = Icons.Outlined.SystemUpdate,
                label = "更新",
                dot = updateDot,
                onClick = onOpenUpdate
            )
            TopAction(
                icon = Icons.Outlined.Campaign,
                label = "公告",
                dot = false,
                onClick = onOpenAnnouncement
            )
            TopAction(
                icon = Icons.Outlined.BugReport,
                label = "反馈",
                dot = false,
                onClick = onOpenFeedback
            )
        }
    }
}

/** 顶部小圆按钮，可带红点 */
@Composable
private fun TopAction(
    icon: ImageVector,
    label: String,
    dot: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Box {
            Icon(
                icon,
                contentDescription = label,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            if (dot) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(cs.error)
                )
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            color = cs.onSurfaceVariant
        )
    }
}
