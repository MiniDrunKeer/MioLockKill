package mio.lock.kill.core.virus

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 病毒扫描器。
 *
 * 基于 [VirusDatabase] 的三种匹配维度，对已安装应用批量检查。
 */
object VirusScanner {

    private const val TAG = "VirusScanner"

    data class Hit(
        val fingerprint: AppFingerprint,
        val results: List<MatchResult>
    ) {
        val maxLevel: Int get() = results.maxOfOrNull { it.entry.level } ?: 0
        val entryNames: List<String> get() = results.map { it.entry.name }.distinct()
        val matchTypes: List<MatchType> get() = results.map { it.type }.distinct()
    }

    data class ScanReport(
        val totalApps: Int,
        val scannedApps: Int,
        val hits: List<Hit>,
        val elapsedMs: Long
    ) {
        val dangerCount: Int get() = hits.count { it.maxLevel >= 2 }
        val safeCount: Int get() = scannedApps - hits.size
    }

    /**
     * 扫描全部已安装应用。
     *
     * @param includeSystem 是否包含系统应用（默认排除，避免误报）
     * @param onProgress 进度回调 (已扫描, 总数, 当前应用名)
     */
    suspend fun scanAll(
        context: Context,
        includeSystem: Boolean = false,
        onProgress: (Int, Int, String) -> Unit = { _, _, _ -> }
    ): ScanReport = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()

        if (VirusDatabase.all.isEmpty()) {
            VirusDatabase.load(context)
        }

        val pm = context.packageManager
        val packages: List<android.content.pm.PackageInfo> = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledPackages(
                    PackageManager.PackageInfoFlags.of(
                        (PackageManager.GET_SIGNING_CERTIFICATES or
                                PackageManager.GET_PERMISSIONS).toLong()
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(
                    PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_PERMISSIONS
                )
            }
        }.getOrElse {
            Log.e(TAG, "获取应用列表失败", it)
            emptyList()
        }

        val targets = if (includeSystem) {
            packages
        } else {
            packages.filter { pi ->
                val flags = pi.applicationInfo?.flags ?: 0
                (flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0
            }
        }
        // 扫描白名单：独立的跳过名单，与防护白名单互不影响
        val whitelisted = ScanWhitelist.packages(context)


        val hits = ArrayList<Hit>()
        var scanned = 0

        for (pi in targets) {
            val fp = VirusDatabase.fingerprint(context, pi) ?: continue
            // 白名单应用直接跳过，不参与扫描
            if (whitelisted.contains(pi.packageName)) {
                scanned++
                onProgress(scanned, targets.size, pi.packageName)
                continue
            }
            scanned++
            onProgress(scanned, targets.size, fp.label.ifBlank { fp.packageName })

            val results = VirusDatabase.check(fp)
            if (results.isNotEmpty()) {
                hits += Hit(fp, results)
                Log.i(TAG, "命中: ${fp.packageName} -> ${results.map { it.entry.name }}")
            }
        }

        val report = ScanReport(
            totalApps = packages.size,
            scannedApps = scanned,
            hits = hits.sortedByDescending { it.maxLevel },
            elapsedMs = System.currentTimeMillis() - started
        )
        Log.i(
            TAG,
            "扫描完成: 共 ${report.scannedApps} 个，命中 ${report.hits.size}，" +
                    "耗时 ${report.elapsedMs}ms"
        )
        report
    }

    /** 单应用检查 */
    fun check(context: Context, packageName: String): Hit? {
        // 已在扫描白名单里的应用不参与检查
        if (ScanWhitelist.contains(context, packageName)) return null
        val fp = VirusDatabase.fingerprint(context, packageName) ?: return null
        val results = VirusDatabase.check(fp)
        return if (results.isEmpty()) null else Hit(fp, results)
    }
}
