package mio.lock.kill.ui.md3.page.toolbox

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.graphics.BitmapFactory
import java.io.File

/** 长按工具后弹出的操作菜单 */
@Composable
fun ToolActionSheet(
    item: ToolItem,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    var showShortcutDialog by remember { mutableStateOf(false) }
    ToolboxPrefs.favoritesVersion // 订阅收藏变化

    if (showShortcutDialog) {
        ShortcutDialog(
            item = item,
            onDismiss = { showShortcutDialog = false },
            onToast = onToast
        )
        return
    }

    if (!ShortcutHelperSupported(context)) {
        // 某些启动器不支持固定快捷方式，仍然允许收藏
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(Modifier.padding(vertical = 12.dp)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )

                val isFav = ToolboxPrefs.isFavorite(item.id)
                ToolActionRow(
                    icon = { if (isFav) Icon(Icons.Default.Star, null) else Icon(Icons.Outlined.StarBorder, null) },
                    text = if (isFav) "取消收藏" else "收藏"
                ) {
                    val now = ToolboxPrefs.toggleFavorite(context, item.id)
                    onToast(if (now) "已收藏「${item.title}」" else "已取消收藏")
                    onDismiss()
                }

                ToolActionRow(
                    icon = { Icon(Icons.Default.Add, null) },
                    text = "创建桌面快捷方式"
                ) {
                    showShortcutDialog = true
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                }
            }
        }
    }
}

@Composable
private fun ToolActionRow(
    icon: @Composable () -> Unit,
    text: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { icon() }
            Spacer(Modifier.width(16.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private fun ShortcutHelperSupported(context: Context): Boolean =
    ToolShortcutHelper.isShortcutSupported(context)

/**
 * 创建快捷方式对话框：可改名称，可选三种图标来源。
 */
@Composable
fun ShortcutDialog(
    item: ToolItem,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(ToolboxPrefs.shortcutTitle(item.id) ?: item.title) }
    // app / zakko / 自定义文件路径
    var iconKey by remember {
        mutableStateOf(ToolboxPrefs.shortcutIcon(item.id) ?: ToolShortcutHelper.ICON_DEFAULT)
    }

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val ok = ToolShortcutHelper.saveCustomIcon(context, item.id, uri)
            if (ok) {
                iconKey = ToolShortcutHelper.customIconFile(context, item.id).absolutePath
                onToast("已选择自定义图标")
            } else {
                onToast("图片读取失败，请换一张")
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState())) {
                Text("创建快捷方式", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(20) },
                    label = { Text("快捷方式名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(20.dp))
                Text("图标", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconChoice(
                        label = "应用图标",
                        selected = iconKey == ToolShortcutHelper.ICON_DEFAULT,
                        bitmap = remember { drawableToSquareBitmapOf(context, context.applicationInfo.icon) }
                    ) { iconKey = ToolShortcutHelper.ICON_DEFAULT }

                    IconChoice(
                        label = "Zakko",
                        selected = iconKey == ToolShortcutHelper.ICON_ZAKKO,
                        bitmap = remember { drawableToSquareBitmapOf(context, mio.lock.kill.R.drawable.zakko) }
                    ) { iconKey = ToolShortcutHelper.ICON_ZAKKO }

                    // ultra.png 若未放入 drawable 则自动隐藏该选项
                    val ultraRes = remember {
                        context.resources.getIdentifier("ultra", "drawable", context.packageName)
                    }
                    if (ultraRes != 0) {
                        IconChoice(
                            label = "Ultra",
                            selected = iconKey == ToolShortcutHelper.ICON_ULTRA,
                            bitmap = remember(ultraRes) { drawableToSquareBitmapOf(context, ultraRes) }
                        ) { iconKey = ToolShortcutHelper.ICON_ULTRA }
                    }

                    val customFile = ToolShortcutHelper.customIconFile(context, item.id)
                    IconChoice(
                        label = "自定义",
                        selected = iconKey == customFile.absolutePath && customFile.exists(),
                        bitmap = remember(iconKey) {
                            if (customFile.exists()) BitmapFactory.decodeFile(customFile.absolutePath) else null
                        },
                        placeholderIcon = Icons.Default.Image
                    ) {
                        if (!customFile.exists() && iconKey == customFile.absolutePath) {
                            // 文件丢了，回到默认
                            iconKey = ToolShortcutHelper.ICON_DEFAULT
                        }
                        pickImage.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        val name = title.trim().ifBlank { item.title }
                        // 记住用户的选择，下次默认带出来
                        ToolboxPrefs.setShortcutTitle(context, item.id, name)
                        ToolboxPrefs.setShortcutIcon(context, item.id, iconKey)

                        val ok = ToolShortcutHelper.createShortcut(
                            context = context,
                            toolId = item.id,
                            title = name,
                            iconKey = iconKey
                        )
                        onToast(
                            if (ok) "已请求创建快捷方式，请确认"
                            else "启动器不支持创建快捷方式"
                        )
                        onDismiss()
                    }) { Text("创建") }
                }
            }
        }
    }
}

@Composable
private fun IconChoice(
    label: String,
    selected: Boolean,
    bitmap: android.graphics.Bitmap?,
    placeholderIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    // ★ 整块区域（图标 + 文字）都可点击切换
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(
                    if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Icon(
                    painter = androidx.compose.ui.graphics.painter.BitmapPainter(bitmap.asImageBitmap()),
                    contentDescription = label,
                    // tint = Unspecified，保留图片原色，避免被渲染成主题色/黑色
                    tint = androidx.compose.ui.graphics.Color.Unspecified,
                    modifier = Modifier.size(64.dp).clip(CircleShape)
                )
            } else if (placeholderIcon != null) {
                Icon(placeholderIcon, label, modifier = Modifier.size(28.dp))
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Check, null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun drawableBitmap(context: Context, resId: Int): android.graphics.Bitmap? {
    if (resId == 0) return null
    return runCatching {
        val d = context.getDrawable(resId) ?: return null
        val w = d.intrinsicWidth.takeIf { it > 0 } ?: 108
        val h = d.intrinsicHeight.takeIf { it > 0 } ?: 108
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        d.setBounds(0, 0, c.width, c.height)
        d.draw(c)
        bmp
    }.getOrNull()
}

/**
 * 把任意 drawable 渲染成带透明留白的方形图标位图。
 *
 * ★ 修复“快捷方式图标显示为黑色”：
 * 直接把原始 drawable 画进一张正方形画布时，若资源是 AdaptiveIcon / 含透明区域，
 * 未初始化的黑色背景会透出来，桌面端看起来就是一团黑。
 * 这里显式创建透明画布，并让图标按比例居中缩放、四周留出安全边距。
 *
 * @param paddingRatio 四周留白比例（相对边长），0.12 约等于系统图标的视觉留白
 */
private fun drawableToSquareBitmap(
    drawable: android.graphics.drawable.Drawable,
    size: Int = 288,
    paddingRatio: Float = 0.12f,
    mask: Float = 0.22f
): android.graphics.Bitmap {
    val out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    // 透明背景，不填充任何颜色，避免黑色底
    canvas.drawColor(android.graphics.Color.TRANSPARENT)

    val pad = (size * paddingRatio).toInt()
    val inner = size - pad * 2
    if (inner <= 0) return out

    // 圆角矩形裁剪，让非自适应图标看起来与系统圆角一致
    val path = android.graphics.Path().apply {
        addRoundRect(
            android.graphics.RectF(
                pad.toFloat(), pad.toFloat(),
                (pad + inner).toFloat(), (pad + inner).toFloat()
            ),
            size * mask, size * mask,
            android.graphics.Path.Direction.CW
        )
    }
    canvas.save()
    canvas.clipPath(path)

    drawable.setBounds(pad, pad, pad + inner, pad + inner)
    drawable.draw(canvas)
    canvas.restore()

    return out
}

private fun drawableToSquareBitmapOf(context: Context, resId: Int): android.graphics.Bitmap? {
    if (resId == 0) return null
    return runCatching {
        val d = context.getDrawable(resId) ?: return null
        drawableToSquareBitmap(d)
    }.getOrNull()
}

/** 工具箱标题右侧的设置面板：控制收藏与最近使用的显示 */
@Composable
fun ToolboxSettingsDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(Modifier.padding(20.dp)) {
                Text("工具箱设置", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))

                SettingSwitchRow(
                    title = "显示收藏",
                    subtitle = "在工具箱顶部显示已收藏的工具",
                    checked = ToolboxPrefs.showFavorites
                ) { ToolboxPrefs.setShowFavorites(context, it) }

                SettingSwitchRow(
                    title = "显示最近使用",
                    subtitle = "自动记录最近打开的工具",
                    checked = ToolboxPrefs.showRecent
                ) { ToolboxPrefs.setShowRecent(context, it) }

                if (ToolboxPrefs.showRecent && ToolboxPrefs.recent.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            ToolboxPrefs.clearRecent(context)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("清空最近使用记录") }
                }

                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("完成") }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
