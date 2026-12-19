package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
internal fun MiuixAccessibilityErrorDialog(
    reason: String,
    onCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
    WindowDialog(
        show = true,
        title = "启动无障碍失败",
        summary = "自动启动无障碍服务失败，请把日志发给开发者协助排查。",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                colors = CardDefaults.defaultColors(
                    color = colorScheme.errorContainer,
                    contentColor = colorScheme.onErrorContainer
                ),
                insideMargin = PaddingValues(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "失败原因",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onErrorContainer
                    )
                    Text(
                        reason,
                        fontSize = 12.sp,
                        color = colorScheme.onErrorContainer,
                        lineHeight = 18.sp
                    )
                }
            }

            Text(
                "请按以下步骤操作：",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface
            )
            Text(
                "1. 进入「设置 → 工具 → 运行日志」\n" +
                "2. 点击「分享」按钮\n" +
                "3. 把日志文件发给开发者",
                fontSize = 13.sp,
                color = colorScheme.onSurface.copy(alpha = 0.7f),
                lineHeight = 20.sp
            )

            Button(
                onClick = onCopy,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp,
                colors = ButtonDefaults.buttonColors(
                    color = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                )
            ) { Text("复制失败信息") }

            TextButton(
                text = "知道了",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp
            )
        }
    }
}