package mio.lock.kill.core.virus

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import mio.lock.kill.ui.common.viewmodel.scan.MatchedVirus
import mio.lock.kill.ui.common.viewmodel.scan.ScanResult

/**
 * 新病毒库到界面模型的适配。
 *
 * 界面层沿用旧的 [ScanResult] 结构，这里负责转换，避免大面积改 UI。
 */
object VirusResultMapper {

    /**
     * 判定是否视为「确认病毒」。
     *
     * 只有包名精确命中或签名命中才算确认：
     *  - 包名是唯一标识，精确相等基本没有误伤
     *  - 签名代表同一作者，整批样本同源
     *
     * 仅应用名关键词命中时【一律只到疑似】，交给用户确认，
     * 因为改名重打包的正常应用也可能撞词。
     */
    fun isConfirmed(hit: VirusScanner.Hit): Boolean {
        return hit.results.any {
            it.type == MatchType.PACKAGE || it.type == MatchType.CERT
        }
    }

    /**
     * 疑似度。
     *
     * 确认级直接 100；仅关键词命中时按等级与命中条数给分，
     * 上限 79，永远达不到「确定病毒」的视觉档位。
     */
    fun suspicion(hit: VirusScanner.Hit): Int {
        if (isConfirmed(hit)) return 100

        val strongest = hit.results.maxOfOrNull { it.entry.level } ?: 3
        val base = when {
            strongest >= 5 -> 75
            strongest == 4 -> 68
            strongest == 3 -> 58
            strongest == 2 -> 48
            else -> 38
        }
        val bonus = (hit.results.size - 1) * 5
        return (base + bonus).coerceIn(25, 79)
    }

    fun toScanResult(context: Context, hit: VirusScanner.Hit): ScanResult {
        val fp = hit.fingerprint
        val confirmed = isConfirmed(hit)

        val matched = hit.results.map {
            MatchedVirus(
                virusName = it.entry.name,
                description = it.entry.description,
                authorQq = it.entry.authorQq,
                level = it.entry.level
            )
        }

        return ScanResult(
            packageName = fp.packageName,
            appName = fp.label.ifBlank { fp.packageName },
            icon = loadIcon(context, fp.packageName),
            suspicionPercent = suspicion(hit),
            level = hit.maxLevel,
            isConfirmedVirus = confirmed,
            matchedViruses = matched,
            matchedSignCount = hit.results.count { it.type == MatchType.CERT },
            matchedKeywordCount = hit.results.count { it.type == MatchType.NAME },
            matchedPackageCount = hit.results.count { it.type == MatchType.PACKAGE }
        )
    }

    fun toScanResults(context: Context, hits: List<VirusScanner.Hit>): List<ScanResult> =
        hits.map { toScanResult(context, it) }
            .sortedByDescending { it.suspicionPercent }

    /** 取应用图标 */
    private fun loadIcon(context: Context, packageName: String): Bitmap? = runCatching {
        val drawable: Drawable = context.packageManager.getApplicationIcon(packageName)
        when (drawable) {
            is BitmapDrawable -> drawable.bitmap
            else -> {
                val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 96
                val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 96
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bmp
            }
        }
    }.getOrNull()
}
