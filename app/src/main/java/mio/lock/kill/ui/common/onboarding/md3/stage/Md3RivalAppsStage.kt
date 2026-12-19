package mio.lock.kill.ui.common.onboarding.md3.stage

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import mio.lock.kill.ui.common.onboarding.OnboardingCommon
import mio.lock.kill.ui.common.onboarding.RivalApp
import mio.lock.kill.ui.common.onboarding.RivalAppRepository
import mio.lock.kill.ui.common.onboarding.RivalQuotes

@Composable
fun Md3RivalAppsStage(onCanNext: (Boolean) -> Unit) {
    val context = LocalContext.current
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
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            quote,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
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
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
        AlertDialog(
            onDismissRequest = { target = null },
            title = { Text(target!!.appName) },
            text = {
                Text(
                    RivalQuotes.random(RivalQuotes.perApp),
                    color = MaterialTheme.colorScheme.primary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    OnboardingCommon.uninstallViaSystem(context, target!!.packageName)
                    rivals = rivals.filter { it.packageName != target!!.packageName }
                    target = null
                }) { Text("卸载") }
            },
            dismissButton = {
                TextButton(onClick = { target = null }) { Text("算了") }
            }
        )
    }
}

@Composable
private fun RivalCard(r: RivalApp, onDelete: () -> Unit) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme

    val iconBitmap = remember(r.packageName) {
        try {
            context.packageManager.getApplicationIcon(r.packageName)
                .toBitmap(96, 96)
                .asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App 图标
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
                        .background(colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        r.appName.take(1),
                        color = colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    r.appName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    r.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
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
