package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MiuixProtectMainButton(
    isProtectionActive: Boolean,
    isStartingProtection: Boolean,
    keepAliveEnabled: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
    val btnBg = when {
        isStartingProtection -> colorScheme.primary.copy(alpha = 0.6f)
        isProtectionActive -> colorScheme.error
        else -> colorScheme.primary
    }
    val btnContent = if (isProtectionActive) colorScheme.onError else colorScheme.onPrimary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(btnBg)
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
                tint = btnContent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    keepAliveEnabled -> "极强保活中（长按关闭）"
                    isProtectionActive -> "防护已开启（长按开保活）"
                    else -> "开启防护"
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = btnContent
            )
        }
    }
}