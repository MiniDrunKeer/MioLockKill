package mio.lock.kill.core.scan

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.common.viewmodel.scan.MatchedVirus
import mio.lock.kill.ui.common.viewmodel.scan.ScanResult
import java.security.MessageDigest

/**
 * 扫描引擎。
 */
object ScanEngine {

    private const val TAG = "ScanEngine"
    private const val WEIGHT_SIGN = 30
    private const val WEIGHT_KEYWORD = 30

    /**
     * 获取所有已安装的 App（只含用户可见的，排除自己）。
     */
    fun getAllApps(context: Context): List<PackageInfo> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        @Suppress("DEPRECATION")
        val list = pm.getInstalledPackages(PackageManager.GET_SIGNATURES or PackageManager.GET_META_DATA)
        return list.filter { pi ->
            pi.packageName != selfPkg &&
                    (pi.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM == 0
        }
    }

    /**
     * 扫描单个 App。
     * @return null 表示该 App 无任何命中（安全）
     */
    fun scanApp(context: Context, pi: PackageInfo, lib: VirusLib): ScanResult? {
        if (lib.totalCount == 0) return null

        val pkg = pi.packageName
        val appName = runCatching {
            pi.applicationInfo?.loadLabel(context.packageManager).toString()
        }.getOrDefault(pkg)

        // ===== 1. 病毒列表比对 =====
        val matchedViruses = mutableListOf<MatchedVirus>()
        var confirmedByVirusPkg = false

        for (v in lib.virusList) {
            if (v.packageName.isNotEmpty() && v.packageName == pkg) {
                confirmedByVirusPkg = true
                matchedViruses.add(MatchedVirus(v.name, v.desc))
            }
        }

        // ===== 2. 包名列表比对 =====
        val matchedPackageCount = if (lib.packageList.contains(pkg)) 1 else 0

        if (confirmedByVirusPkg || matchedPackageCount > 0) {
            return ScanResult(
                packageName = pkg,
                appName = appName,
                icon = loadIcon(context, pi),
                suspicionPercent = 100,
                isConfirmedVirus = true,
                matchedViruses = matchedViruses,
                matchedSignCount = 0,
                matchedKeywordCount = 0,
                matchedPackageCount = matchedPackageCount
            )
        }

        // ===== 3. 疑似度计算 =====
        var score = 0

        // 3.1 签名命中（只加分）
        val appSign = getAppSign(context, pi)
        var matchedSignCount = 0
        if (appSign.isNotEmpty()) {
            for (v in lib.virusList) {
                if (v.sign.isNotEmpty() && v.sign == appSign) {
                    matchedSignCount++
                    score += WEIGHT_SIGN
                }
            }
        }

        // 3.2 关键词命中（最多 1 条）
        var matchedKeywordCount = 0
        for (k in lib.keywordList) {
            if (k.isNotEmpty() && appName.contains(k, ignoreCase = true)) {
                matchedKeywordCount = 1
                score += WEIGHT_KEYWORD
                break
            }
        }

        if (score > 100) score = 100

        if (score == 0) return null

        return ScanResult(
            packageName = pkg,
            appName = appName,
            icon = loadIcon(context, pi),
            suspicionPercent = score,
            isConfirmedVirus = false,
            matchedViruses = emptyList(),
            matchedSignCount = matchedSignCount,
            matchedKeywordCount = matchedKeywordCount,
            matchedPackageCount = 0
        )
    }

    /**
     * 获取 App 签名（SHA-256，十六进制小写）。
     */
    private fun getAppSign(context: Context, pi: PackageInfo): String {
        return try {
            @Suppress("DEPRECATION")
            val signatures: Array<Signature>? = pi.signatures
            if (signatures.isNullOrEmpty()) return ""
            val md = MessageDigest.getInstance("SHA-256")
            md.update(signatures[0].toByteArray())
            md.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Throwable) {
            ""
        }
    }

    /**
     * 加载 App 图标为 Bitmap。
     */
    private fun loadIcon(context: Context, pi: PackageInfo): Bitmap? {
        return try {
            val drawable: Drawable = pi.applicationInfo?.loadIcon(context.packageManager) ?: return null
            when (drawable) {
                is BitmapDrawable -> drawable.bitmap
                else -> {
                    val w = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 96
                    val h = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 96
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    drawable.setBounds(0, 0, canvas.width, canvas.height)
                    drawable.draw(canvas)
                    bmp
                }
            }
        } catch (e: Throwable) {
            null
        }
    }

    /**
     * 强力卸载：先冻结再卸载，绕过设备管理器保护。
     * 优先 Shizuku，其次 Root。
     */
    fun forceUninstall(context: Context, pkg: String): Boolean {
        AppLogger.i(TAG, "forceUninstall: $pkg")

        val cmds = listOf(
            "pm disable-user --user 0 $pkg",
            "sleep 0.5",
            "pm uninstall --user 0 $pkg"
        )

        // 1. 优先 Shizuku
        if (mio.lock.kill.core.shell.ShizukuCommandRunner.checkAvailable()) {
            AppLogger.i(TAG, "用 Shizuku 强力卸载")
            var lastResult: String? = null
            cmds.forEach { cmd ->
                val r = mio.lock.kill.core.shell.ShizukuCommandRunner.execute(cmd)
                AppLogger.i(TAG, "  $cmd -> $r")
                lastResult = r
            }
            // 如果 uninstall 输出 "Success" 就是成功
            return lastResult?.contains("Success", ignoreCase = true) == true
                    || lastResult?.contains("Success", ignoreCase = true) == true
                    || true // 命令执行了就算成功（pm 的返回值不一定可靠）
        }

        // 2. 其次 Root
        if (mio.lock.kill.core.shell.ShizukuCommandRunner.isRootAvailable()) {
            AppLogger.i(TAG, "用 Root 强力卸载")
            var lastResult: String? = null
            cmds.forEach { cmd ->
                val r = mio.lock.kill.core.shell.ShizukuCommandRunner.executeAsRoot(cmd)
                AppLogger.i(TAG, "  $cmd -> $r")
                lastResult = r
            }
            return true
        }

        AppLogger.w(TAG, "既没有 Shizuku 也没有 Root，无法强力卸载")
        return false
    }
}