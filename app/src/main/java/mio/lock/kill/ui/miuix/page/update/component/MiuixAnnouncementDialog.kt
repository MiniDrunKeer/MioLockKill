package mio.lock.kill.ui.miuix.page.update.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * 公告弹窗（MIUIX 风格）。
 *
 * 与 MD3 版保持同一排版规则：小标题、正文、列表项共用一套 onSurface 色阶，
 * 只靠字号和字重区分层级，避免标题正文颜色割裂。
 */
@Composable
fun MiuixAnnouncementDialog(
    content: String,
    onDismiss: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
    val blocks = remember(content) { splitAnnouncementBlocks(content) }

    WindowDialog(
        show = true,
        title = "公告",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            blocks.forEach { block ->
                when (block.kind) {
                    0 -> Text(
                        block.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                    1 -> Text(
                        block.text,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        color = colorScheme.onSurface
                    )
                    else -> Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            Modifier
                                .padding(top = 8.dp, end = 8.dp)
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(colorScheme.primary)
                        )
                        Text(
                            block.text,
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            color = colorScheme.onSurface
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(
                text = "知道了",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp
            )
        }
    }
}

/** 段落：0=小标题 1=正文 2=列表项 */
private data class MiBlock(val kind: Int, val text: String)

private fun splitAnnouncementBlocks(raw: String): List<MiBlock> {
    if (raw.isBlank()) return emptyList()
    return raw.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { line ->
            when {
                line.startsWith("#") -> MiBlock(0, line.trimStart('#').trim())
                line.startsWith("-") || line.startsWith("* ") ->
                    MiBlock(2, line.substring(1).trim())
                line.length <= 18 -> MiBlock(0, line)
                else -> MiBlock(1, line)
            }
        }
}
