package mio.lock.kill.ui.md3.page.virus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.ui.draw.rotate
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mio.lock.kill.MyApplication
import mio.lock.kill.core.virus.VirusEntry
import mio.lock.kill.core.virus.VirusRepository
import mio.lock.kill.ui.common.motion.enterFadeUp
import mio.lock.kill.ui.common.motion.rememberSpin
import mio.lock.kill.ui.common.toast.MioToasterHolder

/**
 * 病毒库管理页。
 *
 * 展示当前生效的全部规则，支持启用/停用、云端同步与恢复内置。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VirusLibScreen(onBack: () -> Unit) {
    val context = MyApplication.instance ?: return
    val scope = rememberCoroutineScope()

    var rules by remember { mutableStateOf(VirusRepository.load(context)) }
    var syncing by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf("共 ${rules.size} 条规则") }

    val spin by rememberSpin(enabled = syncing)

    fun reload() {
        rules = VirusRepository.load(context)
        summary = "共 ${rules.size} 条规则"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("病毒库") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("返回") }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (syncing) return@IconButton
                            syncing = true
                            scope.launch {
                                val r = VirusRepository.syncRemote(context)
                                syncing = false
                                when (r) {
                                    is VirusRepository.SyncResult.AlreadyLatest ->
                                        MioToasterHolder.info("已是最新")
                                    is VirusRepository.SyncResult.Updated -> {
                                        reload()
                                        MioToasterHolder.success("已更新 ${r.count} 条")
                                    }
                                    is VirusRepository.SyncResult.Failed ->
                                        MioToasterHolder.error("同步失败：${r.msg}")
                                }
                            }
                        }
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "同步",
                            modifier = Modifier.rotateBy(spin)
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .enterFadeUp(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.BugReport,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                summary,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "包名 ${rules.count { it.packageName.isNotBlank() }} · " +
                                    "名称 ${rules.count { it.nameKeyword.isNotBlank() }} · " +
                                    "签名 ${rules.count { it.certHash.isNotBlank() }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            items(rules, key = { it.id }) { entry ->
                RuleCard(
                    entry = entry,
                    onToggle = { on ->
                        VirusRepository.setEnabled(context, entry.id, on)
                        reload()
                    }
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(onClick = {
                        VirusRepository.resetToBuiltin(context)
                        reload()
                        MioToasterHolder.info("已恢复内置规则")
                    }) {
                        Text("恢复内置规则")
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun RuleCard(entry: VirusEntry, onToggle: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (entry.level >= 3) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = entry.enabled, onCheckedChange = onToggle)
            }
            if (entry.packageName.isNotBlank()) {
                Text(
                    "包名：${entry.packageName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (entry.nameKeyword.isNotBlank()) {
                Text(
                    "关键词：${entry.nameKeyword}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (entry.certHash.isNotBlank()) {
                Text(
                    "签名：${entry.certHash.take(16)}…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (entry.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    entry.description,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

private fun Modifier.rotateBy(degrees: Float): Modifier =
    this.then(Modifier.rotate(degrees))
