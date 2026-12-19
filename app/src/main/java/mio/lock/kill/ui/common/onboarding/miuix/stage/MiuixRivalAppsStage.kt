package mio.lock.kill.ui.common.onboarding.miuix.stage

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import mio.lock.kill.ui.common.onboarding.OnboardingCommon
import mio.lock.kill.ui.common.onboarding.RivalApp
import mio.lock.kill.ui.common.onboarding.RivalAppRepository
import mio.lock.kill.ui.common.onboarding.RivalQuotes
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixRivalAppsStage(onCanNext: (Boolean) -> Unit) {
    val context = LocalContext.current
    val colorScheme = MiuixTheme.colorScheme
    var loading by remember { mutableStateOf(true) }
    var rivals by remember { mutableStateOf<List<RivalApp>>(emptyList()) }
    var quote by remember { mutableStateOf(RivalQuotes.random(RivalQuotes.perApp)) }
    var target by remember { mutableStateOf<RivalApp?>(null) }

    LaunchedEffect(Unit) {
        onCanNext(false)
        val pkgs = RivalAppRepository.fetchPackageList()
        rivals = pkgs.filter { OnboardingCommon.isInstalled(context, it) }
            .map { RivalApp(it, OnboardingCommon.appLabel(context, it)) }
        if (rivals.isEmpty()) quote = RivalQuotes.random(RivalQuotes.noRival)
        loading = false
        onCanNext(true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            "世子之争向来如此",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(quote, fontSize = 14.sp, color = colorScheme.primary)
        Spacer(Modifier.height(20.dp))

        when {
            loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
            rivals.isEmpty() -> Text(
                "没检测到同类 App~",
                fontSize = 14.sp,
                color = colorScheme.onSurface.copy(alpha = 0.6f)
            )
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(rivals, key = { it.packageName }) { r ->
                    RivalCard(r, onDelete = { target = r })
                }
            }
        }
    }

    if (target != null) {
        WindowDialog(
            show = true,
            title = target!!.appName,
            onDismissRequest = { target = null }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    RivalQuotes.random(RivalQuotes.perApp),
                    fontSize = 14.sp,
                    color = colorScheme.primary
                )
                Button(
                    onClick = {
                        OnboardingCommon.uninstallViaSystem(context, target!!.packageName)
                        rivals = rivals.filter { it.packageName != target!!.packageName }
                        target = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                ) { Text("卸载") }
                TextButton(
                    text = "算了",
                    onClick = { target = null },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp
                )
            }
        }
    }
}

@Composable
private fun RivalCard(r: RivalApp, onDelete: () -> Unit) {
    val context = LocalContext.current
    val colorScheme = MiuixTheme.colorScheme

    val iconBitmap = remember(r.packageName) {
        try {
            context.packageManager.getApplicationIcon(r.packageName)
                .toBitmap(96, 96)
                .asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        r.appName.take(1),
                        fontSize = 18.sp,
                        color = colorScheme.onSurface.copy(alpha = 0.6f),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    r.appName,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    r.packageName,
                    fontSize = 12.sp,
                    color = colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }

            Spacer(Modifier.width(8.dp))

            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "卸载",
                    tint = colorScheme.error
                )
            }
        }
    }
}
