package mio.lock.kill.ui.md3.page.protect.component

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mio.lock.kill.core.protect.FreezeAbility

/**
 * 权限通道卡片。
 *
 * 点击 Shizuku 走【本 App 内置的授权页】（dev.stellar.hijack.MainActivity），
 * 不再跳外部 Shizuku 管理器 —— 那个装了也未必是我们用的这套服务。
 */
@Composable
fun PrivilegeQuickCard(
    onOpenShizuku: () -> Unit,
    onOpenDeviceOwner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val hasShell = FreezeAbility.hasShell()
    val isOwner = FreezeAbility.isDeviceOwner(context)
    val isAdmin = FreezeAbility.isAdminActive(context)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PriviTile(
            icon = Icons.Outlined.Terminal,
            title = "Shizuku / Root 授权",
            subtitle = if (hasShell) "已连接 · 脚本防护可用" else "未连接 · 防护无法启动",
            state = if (hasShell) TileState.OK else TileState.Missing,
            onClick = onOpenShizuku
        )
        PriviTile(
            icon = Icons.Outlined.AdminPanelSettings,
            title = "设备所有者",
            subtitle = when {
                isOwner -> "已激活 · 可用 DPM 硬冻结"
                isAdmin -> "仅设备管理员 · 建议升级"
                else -> "未激活 · 冻结强度较低"
            },
            state = when {
                isOwner -> TileState.OK
                isAdmin -> TileState.Warn
                else -> TileState.Missing
            },
            onClick = onOpenDeviceOwner
        )
    }
}

private enum class TileState { OK, Warn, Missing }

@Composable
private fun PriviTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    state: TileState,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val accent = when (state) {
        TileState.OK -> cs.primary
        TileState.Warn -> cs.tertiary
        else -> cs.error
    }
    val bg = when (state) {
        TileState.OK -> cs.surfaceContainer
        TileState.Warn -> cs.tertiaryContainer
        else -> cs.errorContainer
    }
    val onBg = when (state) {
        TileState.OK -> cs.onSurface
        TileState.Warn -> cs.onTertiaryContainer
        else -> cs.onErrorContainer
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = onBg
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state == TileState.OK) onBg.copy(alpha = 0.62f) else onBg
                )
            }
            when (state) {
                TileState.OK -> Icon(
                    Icons.Filled.CheckCircle, null,
                    tint = accent, modifier = Modifier.size(18.dp)
                )
                else -> Icon(
                    Icons.Rounded.Warning, null,
                    tint = accent, modifier = Modifier.size(17.dp)
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                tint = onBg.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** 赞助卡片 */
@Composable
fun SponsorCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = cs.tertiaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "支持一下开发",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onTertiaryContainer
                )
                Text(
                    "你的支持是持续更新的动力",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onTertiaryContainer.copy(alpha = 0.7f)
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                tint = cs.onTertiaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** 跳转工具 */
object PrivilegeLinks {

    /** Shizuku 授权页：本 App 内置的 hijack 管理界面 */
    fun openShizuku(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(context, Class.forName("dev.stellar.hijack.MainActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)

    /** 设备所有者页：本 App 自己的 Activity */
    fun openDeviceOwner(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(context, Class.forName("mio.lock.kill.DeviceOwnerActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)

    /** 设备管理设置页（找不到自有页面时兜底） */
    fun openDeviceAdminSettings(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)

    /** 打开链接 */
    fun openUrl(context: Context, url: String): Boolean = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)
}
