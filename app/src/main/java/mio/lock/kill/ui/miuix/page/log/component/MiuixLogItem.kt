package mio.lock.kill.ui.miuix.page.log.component

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.log.LogEntry
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
internal fun MiuixLogItem(
    entry: LogEntry,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme

    val containerColor = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainer
    val contentColor = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        colors = CardDefaults.defaultColors(color = containerColor),
        insideMargin = PaddingValues(0.dp),
        cornerRadius = 12.dp,
        showIndication = !selectionMode,
        pressFeedbackType = PressFeedbackType.Tilt
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            if (selectionMode) {
                if (selected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        null,
                        tint = colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                } else {
                    Icon(
                        Icons.Filled.RadioButtonUnchecked,
                        null,
                        tint = colorScheme.onSurface.copy(alpha = 0.4f),
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
            }

            Box(
                modifier = Modifier
                    .padding(top = 3.dp)
                    .width(3.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(miuixLevelColor(entry.level))
            )

            Spacer(Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        entry.formattedTime("HH:mm:ss.SSS"),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = contentColor.copy(alpha = 0.6f)
                    )
                    MiuixLogLevelBadge(entry.level)
                    Text(
                        entry.tag,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                        color = miuixLevelColor(entry.level),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    entry.message,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = contentColor,
                    lineHeight = 18.sp
                )
            }
        }
    }
}