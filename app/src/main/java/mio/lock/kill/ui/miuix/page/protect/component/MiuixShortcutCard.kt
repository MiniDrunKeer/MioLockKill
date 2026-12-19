package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.setting.TriggerConfig
import mio.lock.kill.ui.miuix.page.protect.actionText
import mio.lock.kill.ui.miuix.page.protect.iconFor
import mio.lock.kill.ui.miuix.page.protect.triggerTitle
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MiuixShortcutCard(
    normalTrigger: TriggerConfig,
    fullTrigger: TriggerConfig,
    isFullProtection: Boolean,
    onEditNormal: () -> Unit = {},
    onEditFull: () -> Unit = {}
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clickable {
                if (isFullProtection) onEditFull() else onEditNormal()
            },
        insideMargin = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isFullProtection) {
                MiuixShortcutRowContent(
                    icon = iconFor(fullTrigger),
                    title = triggerTitle(fullTrigger),
                    description = actionText(fullTrigger.actions, isFull = true)
                )
            } else {
                MiuixShortcutRowContent(
                    icon = iconFor(normalTrigger),
                    title = triggerTitle(normalTrigger),
                    description = actionText(normalTrigger.actions, isFull = false)
                )
            }
        }
    }
}

@Composable
private fun MiuixShortcutRowContent(
    icon: ImageVector,
    title: String,
    description: String
) {
    val colorScheme = MiuixTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            icon,
            null,
            tint = colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Column {
            Text(
                title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface
            )
            Text(
                description,
                fontSize = 13.sp,
                color = colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }
    }
}