package mio.lock.kill.ui.md3.page.toolbox

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import mio.lock.kill.MainActivity
import java.io.File
import java.io.FileOutputStream

/**
 * 为工具箱条目创建桌面快捷方式。
 *
 * 图标三种来源：
 *  - 默认：本应用图标
 *  - 内置：drawable/zakko
 *  - 自定义：用户从相册选择的图片（复制到应用私有目录后长期可用）
 */
object ToolShortcutHelper {

    const val ICON_DEFAULT = "app"
    const val ICON_ZAKKO = "zakko"
    const val ICON_ULTRA = "ultra"

    private const val CUSTOM_ICON_DIR = "tool_shortcut_icons"

    /** 快捷方式 id 必须稳定且唯一，用工具 id 派生 */
    private fun shortcutId(toolId: String) = "tool_$toolId"

    /** 自定义图标文件的绝对路径 */
    fun customIconFile(context: Context, toolId: String): File =
        File(File(context.filesDir, CUSTOM_ICON_DIR), "$toolId.png")

    /**
     * 把用户选择的图片保存为快捷方式图标。
     * 会压缩到 512px 以内并转成 PNG，避免大图导致快捷方式加载失败。
     */
    fun saveCustomIcon(context: Context, toolId: String, uri: Uri): Boolean {
        return runCatching {
            val bitmap = context.contentResolver.openInputStream(uri).use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return false

            val max = 512
            val scaled = if (bitmap.width > max || bitmap.height > max) {
                val ratio = minOf(max.toFloat() / bitmap.width, max.toFloat() / bitmap.height)
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }

            val dir = File(context.filesDir, CUSTOM_ICON_DIR).apply { mkdirs() }
            FileOutputStream(File(dir, "$toolId.png")).use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            true
        }.getOrDefault(false)
    }

    /**
     * 创建（或更新）桌面快捷方式。
     *
     * @return true 表示系统已接受创建请求；桌面是否立即出现由启动器决定
     */
    fun createShortcut(
        context: Context,
        toolId: String,
        title: String,
        iconKey: String?
    ): Boolean {
        val icon = when {
            iconKey == ICON_ZAKKO -> iconFromDrawable(context, mio.lock.kill.R.drawable.zakko)
            iconKey == ICON_ULTRA -> {
                val res = context.resources.getIdentifier("ultra", "drawable", context.packageName)
                if (res != 0) iconFromDrawable(context, res)
                else iconFromDrawable(context, mio.lock.kill.R.drawable.icon)
            }
            iconKey == ICON_DEFAULT || iconKey == null -> iconFromDrawable(
                context,
                context.applicationInfo.icon.takeIf { it != 0 } ?: mio.lock.kill.R.drawable.icon
            )
            else -> {
                // 自定义图片路径（用户从相册选定）
                val f = File(iconKey)
                if (f.exists()) {
                    val raw = BitmapFactory.decodeFile(f.absolutePath)
                    if (raw != null) {
                        // 自定义照片不做圆角裁剪，但补成透明底的方形，避免被遮罩渲染成黑色
                        IconCompat.createWithBitmap(padToSquare(raw))
                    } else {
                        iconFromDrawable(context, mio.lock.kill.R.drawable.icon)
                    }
                } else {
                    iconFromDrawable(context, mio.lock.kill.R.drawable.icon)
                }
            }
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            // 直接带着工具 id 启动，让主界面自动跳到对应标签
            putExtra(EXTRA_TOOL_ID, toolId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val shortcut = ShortcutInfoCompat.Builder(context, shortcutId(toolId))
            .setShortLabel(title)
            .setLongLabel(title)
            .setIcon(icon)
            .setIntent(intent)
            .build()

        return runCatching {
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        }.getOrDefault(false)
    }

    fun isShortcutSupported(context: Context): Boolean =
        runCatching { ShortcutManagerCompat.isRequestPinShortcutSupported(context) }
            .getOrDefault(false)

    // ---------- 图标辅助 ----------

    private const val SHORTCUT_ICON_SIZE = 288

    private fun iconFromDrawable(context: Context, resId: Int): IconCompat {
        val bmp = runCatching {
            val d = context.getDrawable(resId) ?: error("drawable null")
            toSquareBitmap(d)
        }.getOrElse {
            val d = context.getDrawable(context.applicationInfo.icon)!!
            toSquareBitmap(d)
        }
        return IconCompat.createWithBitmap(bmp)
    }

    /**
     * 渲染成透明底的方形图标。
     *
     * ★ 修复“快捷方式图标显示为黑色”：
     * 原实现直接 draw 到未初始化的画布上；若源图含透明区域，
     * 桌面端（尤其 ColorOS/MIUI 的自适应图标遮罩）会把它渲染成黑色方块。
     * 这里显式透明填充 + 圆角裁剪 + 居中留白，保证任意源图都正常。
     */
    private fun toSquareBitmap(
        drawable: Drawable,
        size: Int = SHORTCUT_ICON_SIZE,
        paddingRatio: Float = 0.12f
    ): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(android.graphics.Color.TRANSPARENT)

        val pad = (size * paddingRatio).toInt()
        val inner = size - pad * 2
        if (inner <= 0) return out

        val rect = android.graphics.RectF(
            pad.toFloat(), pad.toFloat(),
            (pad + inner).toFloat(), (pad + inner).toFloat()
        )
        val path = android.graphics.Path().apply {
            addRoundRect(rect, size * 0.22f, size * 0.22f, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(path)
        drawable.setBounds(pad, pad, pad + inner, pad + inner)
        drawable.draw(canvas)
        canvas.restore()

        return out
    }

    /** 把任意比例图片居中放进透明正方形，四周留白，避免被启动器遮罩裁黑 */
    private fun padToSquare(src: Bitmap, size: Int = SHORTCUT_ICON_SIZE): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(android.graphics.Color.TRANSPARENT)

        val pad = (size * 0.08f).toInt()
        val inner = size - pad * 2
        val ratio = minOf(inner.toFloat() / src.width, inner.toFloat() / src.height)
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        val left = (size - w) / 2
        val top = (size - h) / 2

        canvas.drawBitmap(
            src,
            null,
            android.graphics.Rect(left, top, left + w, top + h),
            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        )
        return out
    }

    const val EXTRA_TOOL_ID = "mio.lock.kill.extra.TOOL_ID"
}
