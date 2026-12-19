package mio.lock.kill.ui.md3.page.protect.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProtectMainButton(
    isProtectionActive: Boolean,
    isStartingProtection: Boolean,
    keepAliveEnabled: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit
) {
    val btnBgColor = if (isProtectionActive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val btnContentColor = if (isProtectionActive) {
        MaterialTheme.colorScheme.onError
    } else {
        MaterialTheme.colorScheme.onPrimary
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(btnBgColor)
            .combinedClickable(
                enabled = !isStartingProtection,
                onClick = onToggle,
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when {
                    keepAliveEnabled -> Icons.Filled.Whatshot
                    isProtectionActive -> Icons.Filled.Stop
                    else -> Icons.Filled.PlayArrow
                },
                null,
                tint = btnContentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    keepAliveEnabled -> "极强保活中（长按关闭）"
                    isProtectionActive -> "防护已开启（长按开保活）"
                    else -> "开启防护"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = btnContentColor
            )
        }
    }
}