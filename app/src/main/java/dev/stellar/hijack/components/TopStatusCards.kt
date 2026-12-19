package dev.stellar.hijack.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TopStatusCards(
    isRunning: Boolean,
    scopeText: String,
    authorizedCount: Int,
    isStopping: Boolean,
    onLongPress: () -> Unit,
    onStopClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 左侧：运行状态
        val cardContainer = if (isRunning) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
        val cardContent = if (isRunning) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

        Card(
            modifier = Modifier
                .weight(1f)
                .pointerInput(Unit) { detectTapGestures(onLongPress = { onLongPress() }) },
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = cardContainer)
        ) {
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Icon(
                        if (isRunning) Icons.Default.CheckCircle else Icons.Default.Warning,
                        null,
                        tint = cardContent,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(if (isRunning) "运行中" else "未运行", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = cardContent)
                    Spacer(Modifier.height(4.dp))
                    Text(if (isRunning) "作用域: $scopeText" else "长按看日志", fontSize = 12.sp, color = cardContent.copy(alpha = 0.8f))
                }

                if (isRunning) {
                    IconButton(
                        onClick = onStopClick,
                        enabled = !isStopping,
                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                    ) {
                        if (isStopping) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = cardContent)
                        } else {
                            Icon(Icons.Default.PowerSettingsNew, contentDescription = "停止服务", tint = cardContent)
                        }
                    }
                }
            }
        }

        // 右侧：授权数量 / 未激活
        Card(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(Modifier.padding(16.dp)) {
                Icon(
                    Icons.Default.Security,
                    null,
                    tint = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(Modifier.height(12.dp))
                if (isRunning) {
                    Text("$authorizedCount 个应用", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("已授权", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("未激活", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text("启动服务后显示", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                }
            }
        }
    }
}
