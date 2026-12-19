package mio.lock.kill.ui.md3.page.protect.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import mio.lock.kill.ui.common.viewmodel.setting.TriggerConfig
import mio.lock.kill.ui.md3.page.protect.iconFor
import mio.lock.kill.ui.md3.page.protect.actionText
import mio.lock.kill.ui.md3.page.protect.triggerTitle

/**
 * 快捷键卡片：显示当前触发方式 + 事件文案。
 * 点击整卡打开编辑对话框。
 */
@Composable
fun ShortcutRow(
    normalTrigger: TriggerConfig,
    fullTrigger: TriggerConfig,
    isFullProtection: Boolean,
    onEditNormal: () -> Unit = {},
    onEditFull: () -> Unit = {}
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (isFullProtection) onEditFull() else onEditNormal()
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isFullProtection) {
                ShortcutRowContent(
                    icon = iconFor(fullTrigger),
                    title = triggerTitle(fullTrigger),
                    description = actionText(fullTrigger.actions, isFull = true)
                )
            } else {
                ShortcutRowContent(
                    icon = iconFor(normalTrigger),
                    title = triggerTitle(normalTrigger),
                    description = actionText(normalTrigger.actions, isFull = false)
                )
            }
        }
    }
}

@Composable
private fun ShortcutRowContent(
    icon: ImageVector,
    title: String,
    description: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}