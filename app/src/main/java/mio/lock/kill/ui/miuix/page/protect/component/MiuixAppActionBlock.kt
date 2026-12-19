package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.protect.AppAction
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
internal fun MiuixAppActionBlock(
    action: AppAction,
    isEnabled: Boolean,
    orderIndex: Int,
    isFirst: Boolean,
    isLast: Boolean,
    canMove: Boolean,
    onToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(
            color = if (isEnabled) colorScheme.primaryContainer.copy(alpha = 0.4f)
            else colorScheme.surfaceContainer
        ),
        insideMargin = PaddingValues(0.dp),
        cornerRadius = 12.dp,
        showIndication = false,
        pressFeedbackType = PressFeedbackType.None
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isEnabled && orderIndex > 0) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "$orderIndex",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onPrimary
                    )
                }
                Spacer(Modifier.width(8.dp))
            }

            Checkbox(
                state = if (isEnabled) ToggleableState.On else ToggleableState.Off,
                onClick = { onToggle() }
            )

            Column(Modifier.weight(1f)) {
                Text(
                    action.label,
                    fontSize = 15.sp,
                    fontWeight = if (isEnabled) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isEnabled) colorScheme.onSurface
                    else colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Text(
                    action.description,
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariantSummary
                )
            }

            if (isEnabled && canMove) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = !isFirst,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowUp,
                        "上移",
                        tint = if (!isFirst) colorScheme.primary
                        else colorScheme.onSurfaceVariantSummary.copy(alpha = 0.3f),
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = !isLast,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        "下移",
                        tint = if (!isLast) colorScheme.primary
                        else colorScheme.onSurfaceVariantSummary.copy(alpha = 0.3f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}