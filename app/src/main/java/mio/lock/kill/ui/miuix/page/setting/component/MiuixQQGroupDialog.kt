package mio.lock.kill.ui.miuix.page.setting.component
import mio.lock.kill.ui.common.toast.MioToasterHolder

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Group
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import mio.lock.kill.ui.common.data.QQGroup
import mio.lock.kill.ui.common.data.QQGroups
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixQQGroupDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    WindowDialog(
        show = true,
        title = "加入交流群",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QQGroups.ALL.forEach { group ->
                QQGroupItem(
                    group = group,
                    onJoin = { joinQQ(context, group) },
                    onCopy = { copyQQ(context, group) }
                )
            }

            TextButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                minWidth = 0.dp
            )
        }
    }
}

@Composable
private fun QQGroupItem(
    group: QQGroup,
    onJoin: () -> Unit,
    onCopy: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // ★ 群头像
            QQGroupAvatar(group)

            Spacer(Modifier.width(12.dp))

            // 群名 + 群号（点击整块进 QQ）
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onJoin() }
            ) {
                Text(
                    text = group.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (group.number.isEmpty()) "群号待填"
                           else "群号：${group.number}",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }

            // ★ 复制按钮
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Outlined.ContentCopy,
                    "复制群号",
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun QQGroupAvatar(group: QQGroup) {
    val url = if (group.number.isEmpty()) null
              else "https://p.qlogo.cn/gh/${group.number}/${group.number}/640/"

    if (url != null) {
        AsyncImage(
            model = url,
            contentDescription = group.name,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.Group,
                null,
                tint = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

private fun joinQQ(context: Context, group: QQGroup) {
    if (group.number.isEmpty()) {
        MioToasterHolder.show("该群号未填写")
        return
    }

    // 跳转 QQ
    try {
        val url = "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=${group.number}&card_type=group&source=external"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        } else {
            MioToasterHolder.error("未安装 QQ")
        }
    } catch (e: Exception) {
        MioToasterHolder.error("跳转失败")
    }
}

private fun copyQQ(context: Context, group: QQGroup) {
    if (group.number.isEmpty()) {
        MioToasterHolder.show("该群号未填写")
        return
    }
    try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("qq", group.number))
        MioToasterHolder.success("已复制群号：${group.number}")
    } catch (e: Exception) {
        MioToasterHolder.error("复制失败")
    }
}
