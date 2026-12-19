package mio.lock.kill.ui.miuix.page.scan.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.scan.ScanResult
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixScanResultList(
    results: List<ScanResult>,
    hasScanned: Boolean,
    onDetail: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onForceUninstall: (String) -> Unit,
    onIgnore: (String) -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme

    if (results.isEmpty() && hasScanned) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "本次扫描未发现可疑应用",
                fontSize = 15.sp,
                color = colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center
            )
        }
        return
    }

    if (results.isEmpty()) return

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        results.forEach { r ->
            MiuixScanResultItem(
                result = r,
                onDetail = { onDetail(r.packageName) },
                onUninstall = { onUninstall(r.packageName) },
                onForceUninstall = { onForceUninstall(r.packageName) },
                onIgnore = { onIgnore(r.packageName) }
            )
        }
    }
}