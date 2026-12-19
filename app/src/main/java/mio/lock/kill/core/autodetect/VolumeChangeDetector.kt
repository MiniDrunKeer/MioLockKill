package mio.lock.kill.core.autodetect

import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * 音量变化检测。
 *
 * 通过 dumpsys audio 抓最近的音量修改记录，解析出：
 * - 时间戳（判断是否新鲜）
 * - 应用包名
 * - 音量值
 *
 * 新鲜 + 非白名单 + 非系统应用 → 上报。
 */
class VolumeChangeDetector {

    private companion object {
        const val TAG = "VolumeChangeDetector"
        const val EVENT_MAX_AGE_MS = 5000L
    }

    private var lastDumpsysLine = ""

    /**
     * 执行一次检测。
     *
     * @param selfPackage 自己的包名
     * @param isWhitelisted 白名单判断
     * @param isSystemApp 系统应用判断
     * @param onDetected (pkg, reason) 回调
     */
    fun detect(
        selfPackage: String,
        isWhitelisted: (String) -> Boolean,
        isSystemApp: (String) -> Boolean,
        onDetected: (pkg: String, reason: String) -> Unit
    ) {
        val cmd = "dumpsys audio | grep \"setStreamVolume(stream:STREAM_MUSIC\" | tail -n1"
        val line = ShizukuCommandRunner.execute(cmd)

        if (line.isNullOrBlank()) return
        if (line == lastDumpsysLine) return
        lastDumpsysLine = line

        // 时间戳解析
        val timeMatch = Regex("""^(\d{2}-\d{2})\s+(\d{2}):(\d{2}):(\d{2}):(\d{3})""").find(line) ?: return
        try {
            val monthDay = timeMatch.groupValues[1]
            val hh = timeMatch.groupValues[2]
            val mm = timeMatch.groupValues[3]
            val ss = timeMatch.groupValues[4]
            val ms = timeMatch.groupValues[5]

            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            val fullTimeStr = "$currentYear-$monthDay $hh:$mm:$ss"

            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            sdf.timeZone = TimeZone.getDefault()

            val eventTime = (sdf.parse(fullTimeStr)?.time ?: 0L) + ms.toLong()
            val ageMs = System.currentTimeMillis() - eventTime

            if (ageMs > EVENT_MAX_AGE_MS || ageMs < -60000L) return
        } catch (e: Exception) {
            return
        }

        // 提取 index + pkg
        val idxMatch = Regex("""index:(\d+)""").find(line) ?: return
        val pkgMatch = Regex("""from\s+([^\s]+)""").find(line) ?: return

        val idx = idxMatch.groupValues[1].toIntOrNull() ?: return
        val srcPkg = pkgMatch.groupValues[1].trim()

        AppLogger.i(TAG, "检测到音量变化: $srcPkg → $idx")

        if (srcPkg == selfPackage) return
        if (isWhitelisted(srcPkg)) return
        if (isSystemApp(srcPkg)) return

        onDetected(srcPkg, "音量被修改到 $idx")
    }

    /** 壁纸检测/滚动重新开始时清空缓存 */
    fun reset() {
        lastDumpsysLine = ""
    }
}