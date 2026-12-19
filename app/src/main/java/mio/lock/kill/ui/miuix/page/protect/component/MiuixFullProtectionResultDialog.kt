package mio.lock.kill.ui.miuix.page.protect.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
internal fun MiuixFullProtectionResultDialog(
    success: Boolean,
    count: Int,
    onDismiss: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
    WindowDialog(
        show = true,
        title = if (success) "执行完毕" else "执行完成",
        summary = "已强制停止 $count 个第三方应用",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "$count",
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp,
                colors = ButtonDefaults.buttonColors(
                    color = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                )
            ) { Text("知道了") }
        }
    }
}