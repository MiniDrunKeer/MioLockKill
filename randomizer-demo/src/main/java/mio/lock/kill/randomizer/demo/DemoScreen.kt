package mio.lock.kill.randomizer.demo

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.randomizer.Randomizer
import java.io.File

// 把自己这个 APK 改成随机包名，再重新签名装一遍。
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var randomSign by remember { mutableStateOf(true) }
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("准备就绪") }
    var result by remember { mutableStateOf<Randomizer.Result?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("随机自己的包名") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("当前包名", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(context.packageName, style = MaterialTheme.typography.bodyMedium)

                    Spacer(Modifier.height(12.dp))
                    Text("状态", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(status, style = MaterialTheme.typography.bodyMedium)

                    val r = result
                    if (r != null) {
                        Spacer(Modifier.height(10.dp))
                        Text("新包名：${r.packageName}", style = MaterialTheme.typography.bodySmall)
                        Text("新应用名：${r.appName}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "签名：" + if (r.signedWithRandomKey) "随机密钥" else "固定调试密钥",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("随机签名（每次不同）", modifier = Modifier.weight(1f))
                Switch(checked = randomSign, onCheckedChange = { randomSign = it })
            }

            if (running) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    running = true
                    progress = 0
                    result = null
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                val self = SelfApk.copy(context)
                                Randomizer.process(
                                    context = context,
                                    source = self,
                                    newPackage = null,
                                    signMode = if (randomSign) {
                                        Randomizer.SignMode.RANDOM
                                    } else {
                                        Randomizer.SignMode.DEBUG
                                    },
                                    onProgress = { p, msg ->
                                        progress = p
                                        status = msg
                                    }
                                )
                            }
                        }.onSuccess {
                            result = it
                            status = "完成，可以安装"
                        }.onFailure {
                            status = "失败：${it.message}"
                        }
                        running = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !running
            ) {
                Text("随机化本应用")
            }

            val r = result
            if (r != null) {
                Button(
                    onClick = {
                        runCatching {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.files",
                                r.apk
                            )
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "application/vnd.android.package-archive")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }.onFailure { status = "安装失败：${it.message}" }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("安装随机包名的版本")
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "改包名后是一个独立的应用，会和当前版本共存。装好之后当前这个 demo 就可以卸载了。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// 把自己正在运行的 APK 复制出来，避免直接读系统路径。
object SelfApk {

    fun copy(context: android.content.Context): File {
        val info = context.applicationInfo
        val src = File(info.sourceDir)
        val dst = File(context.cacheDir, "self.apk")
        src.inputStream().use { input ->
            dst.outputStream().use { input.copyTo(it) }
        }
        return dst
    }
}
