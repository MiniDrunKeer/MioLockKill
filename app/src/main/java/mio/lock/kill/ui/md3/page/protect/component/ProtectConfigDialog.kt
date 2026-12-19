package mio.lock.kill.ui.md3.page.protect.component

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.auth.AuthModeManager
import mio.lock.kill.ui.common.toast.MioToasterHolder
import roro.stellar.Stellar

@Composable
fun ProtectConfigDialog(
    initialAuthMode: String,
    initialIsFull: Boolean,
    hasRoot: Boolean,
    hasShizuku: Boolean,
    onConfirm: (authMode: String, isFull: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var authMode by remember { mutableStateOf(initialAuthMode) }
    var isFull by remember { mutableStateOf(initialIsFull) }

    var rootAvailable by remember { mutableStateOf(hasRoot) }
    var shizukuAvailable by remember { mutableStateOf(hasShizuku) }

    var requestingMode by remember { mutableStateOf<String?>(null) }

    /** 点击 Root */
    fun onClickRoot() {
        if (rootAvailable) {
            authMode = AuthModeManager.MODE_ROOT
            return
        }
        if (requestingMode != null) return

        requestingMode = AuthModeManager.MODE_ROOT
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val process = Runtime.getRuntime().exec("su -c exit")
                    process.waitFor()
                    AuthModeManager.isRootAvailable()
                } catch (e: Exception) {
                    false
                }
            }
            requestingMode = null
            if (ok) {
                rootAvailable = true
                authMode = AuthModeManager.MODE_ROOT
            } else {
                MioToasterHolder.error("Root 授权失败")
            }
        }
    }

    /** 点击 Stellar */
    fun onClickShizuku() {
        if (shizukuAvailable) {
            authMode = AuthModeManager.MODE_SHIZUKU
            return
        }
        if (requestingMode != null) return

        requestingMode = AuthModeManager.MODE_SHIZUKU
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    if (!Stellar.pingBinder()) {
                        false
                    } else if (Stellar.checkSelfPermission()) {
                        true
                    } else {
                        Stellar.requestPermission("stellar", 1001)
                        var i = 0
                        while (i < 60) {
                            delay(500); i++
                            if (Stellar.checkSelfPermission()) {
                                return@withContext true
                            }
                        }
                        false
                    }
                } catch (e: Exception) {
                    false
                }
            }
            requestingMode = null
            if (ok) {
                shizukuAvailable = true
                authMode = AuthModeManager.MODE_SHIZUKU
            } else {
                MioToasterHolder.error("Stellar 授权失败或未启动")
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (requestingMode == null) onDismiss() },
        title = { Text("配置防护", fontSize = 20.sp) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // ===== 拦截模式 =====
                Text(
                    "拦截模式",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // ---- Root ----
                AuthModeRow(
                    label = "Root",
                    authorized = rootAvailable,
                    selected = authMode == AuthModeManager.MODE_ROOT,
                    loading = requestingMode == AuthModeManager.MODE_ROOT,
                    onClick = { onClickRoot() }
                )

                // ---- Stellar ----
                AuthModeRow(
                    label = "Stellar",
                    authorized = shizukuAvailable,
                    selected = authMode == AuthModeManager.MODE_SHIZUKU,
                    loading = requestingMode == AuthModeManager.MODE_SHIZUKU,
                    onClick = { onClickShizuku() }
                )

                Spacer(Modifier.height(12.dp))

                // ===== 防护范围 =====
                Text(
                    "防护范围",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = isFull,
                            onClick = { isFull = true }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = isFull, onClick = { isFull = true })
                    Text("全面防护", fontSize = 15.sp)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = !isFull,
                            onClick = { isFull = false }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = !isFull, onClick = { isFull = false })
                    Text("普通拦截", fontSize = 15.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(authMode, isFull) },
                enabled = requestingMode == null
            ) { Text("确定") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = requestingMode == null
            ) { Text("取消") }
        }
    )
}

/**
 * 单个拦截模式行。
 * - 已授权：正常文字色
 * - 未授权：文字用 primary 强调色，提示"点击授权"
 * - 申请中：显示 CircularProgressIndicator
 */
@Composable
private fun AuthModeRow(
    label: String,
    authorized: Boolean,
    selected: Boolean,
    loading: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                enabled = !loading,
                onClick = onClick
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            enabled = !loading
        )

        Text(
            text = label + if (!authorized) "（点击授权）" else "",
            fontSize = 15.sp,
            color = if (authorized)
                MaterialTheme.colorScheme.onSurface
            else
                MaterialTheme.colorScheme.primary
        )

        if (loading) {
            Spacer(Modifier.width(8.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}