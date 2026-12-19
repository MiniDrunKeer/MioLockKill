package mio.lock.kill.ui.miuix.page.scan.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.scan.ScanResult
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixScanVirusDetailDialog(
    result: ScanResult,
    onDismiss: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
    WindowDialog(
        show = true,
        title = if (result.isConfirmedVirus) "确定病毒"
                else "${result.suspicionPercent}% 疑似",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = result.appName,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface
            )
            Text(
                text = result.packageName,
                fontSize = 12.sp,
                color = colorScheme.onSurface.copy(alpha = 0.5f)
            )

            Spacer(Modifier.height(4.dp))

            if (result.isConfirmedVirus && result.matchedViruses.isNotEmpty()) {
                Text(
                    text = "命中的病毒：",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface
                )
                result.matchedViruses.forEach { v ->
                    Column {
                        Text(
                            text = "• ${v.virusName}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.onSurface
                        )
                        if (v.description.isNotEmpty()) {
                            Text(
                                text = v.description,
                                fontSize = 12.sp,
                                color = colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "命中项：",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface
                )
                if (result.matchedSignCount > 0) {
                    Text(
                        text = "• 病毒签名 ${result.matchedSignCount} 条",
                        fontSize = 14.sp,
                        color = colorScheme.onSurface
                    )
                }
                if (result.matchedKeywordCount > 0) {
                    Text(
                        text = "• 关键词 ${result.matchedKeywordCount} 条",
                        fontSize = 14.sp,
                        color = colorScheme.onSurface
                    )
                }
                if (result.matchedPackageCount > 0) {
                    Text(
                        text = "• 包名列表 ${result.matchedPackageCount} 条",
                        fontSize = 14.sp,
                        color = colorScheme.onSurface
                    )
                }
            }
        }
    }
}