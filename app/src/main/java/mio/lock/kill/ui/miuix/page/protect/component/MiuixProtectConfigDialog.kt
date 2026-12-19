package mio.lock.kill.ui.miuix.page.protect.component

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.auth.AuthModeManager
import mio.lock.kill.ui.common.toast.MioToasterHolder
import roro.stellar.Stellar
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixProtectConfigDialog(
    initialAuthMode: String,
    initialIsFull: Boolean,
    hasRoot: Boolean,
    hasShizuku: Boolean,
    onConfirm: (authMode: String, isFull: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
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

    /** 点击 Shizuku */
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

    WindowDialog(
        show = true,
        title = "配置防护",
        onDismissRequest = { if (requestingMode == null) onDismiss() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ===== 拦截模式 =====
            Text(
                "拦截模式",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface.copy(alpha = 0.6f)
            )

            MiuixOptionRow(
                text = "Root" + if (!rootAvailable) "（点击授权）" else "",
                selected = authMode == AuthModeManager.MODE_ROOT,
                enabled = requestingMode == null,
                loading = requestingMode == AuthModeManager.MODE_ROOT,
                highlighted = !rootAvailable,
                onClick = { onClickRoot() }
            )

            MiuixOptionRow(
                text = "Stellar" + if (!shizukuAvailable) "（点击授权）" else "",
                selected = authMode == AuthModeManager.MODE_SHIZUKU,
                enabled = requestingMode == null,
                loading = requestingMode == AuthModeManager.MODE_SHIZUKU,
                highlighted = !shizukuAvailable,
                onClick = { onClickShizuku() }
            )

            Spacer(Modifier.height(12.dp))

            // ===== 防护范围 =====
            Text(
                "防护范围",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface.copy(alpha = 0.6f)
            )

            MiuixOptionRow(
                text = "全面防护",
                selected = isFull,
                enabled = true,
                loading = false,
                highlighted = false,
                onClick = { isFull = true }
            )

            MiuixOptionRow(
                text = "普通拦截",
                selected = !isFull,
                enabled = true,
                loading = false,
                highlighted = false,
                onClick = { isFull = false }
            )

            Spacer(Modifier.height(16.dp))

            // ===== 按钮 =====
            Button(
                onClick = { onConfirm(authMode, isFull) },
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp,
                enabled = requestingMode == null
            ) {
                Text("确定")
            }

            TextButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp,
                enabled = requestingMode == null
            )
        }
    }
}

/**
 * Miuix 单个选项行。
 * - highlighted = true：文字用主题强调色（未授权状态）
 * - loading = true：显示进度圈
 */
@Composable
private fun MiuixOptionRow(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    loading: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                enabled = enabled,
                onClick = onClick
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            state = if (selected) ToggleableState.On else ToggleableState.Off,
            onClick = if (enabled) onClick else null,
            enabled = enabled
        )

        Spacer(Modifier.width(8.dp))

        Text(
            text = text,
            fontSize = 15.sp,
            color = when {
                highlighted -> colorScheme.primary
                enabled -> colorScheme.onSurface
                else -> colorScheme.onSurface.copy(alpha = 0.4f)
            }
        )

        if (loading) {
            Spacer(Modifier.width(8.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp)
            )
        }
    }
}