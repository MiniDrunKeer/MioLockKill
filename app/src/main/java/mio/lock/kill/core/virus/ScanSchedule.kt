package mio.lock.kill.core.virus

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 定时轮查配置。
 *
 * 用户可开关，并自定义间隔（分钟）。
 */
data class ScanScheduleConfig(
    val enabled: Boolean = false,
    val intervalMinutes: Int = 60
) {
    companion object {
        private const val PREFS = "virus_schedule"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_INTERVAL = "interval_minutes"

        const val MIN_INTERVAL = 5
        const val MAX_INTERVAL = 1440

        fun load(context: Context): ScanScheduleConfig {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return ScanScheduleConfig(
                enabled = p.getBoolean(KEY_ENABLED, false),
                intervalMinutes = p.getInt(KEY_INTERVAL, 60)
                    .coerceIn(MIN_INTERVAL, MAX_INTERVAL)
            )
        }

        fun save(context: Context, config: ScanScheduleConfig) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, config.enabled)
                .putInt(KEY_INTERVAL, config.intervalMinutes.coerceIn(MIN_INTERVAL, MAX_INTERVAL))
                .apply()
        }
    }
}

/**
 * 定时轮查调度器。
 *
 * 开启后按固定间隔扫描一遍已安装应用，命中结果交给 [onHit] 处理。
 * 进程内单例，重复 start 会被忽略。
 */
object ScanScheduler {

    private const val TAG = "ScanScheduler"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    @Volatile
    var lastScanAt: Long = 0L
        private set

    val isRunning: Boolean get() = job?.isActive == true

    /**
     * 启动轮查。
     *
     * @param onHit 每次扫描完成后回调命中列表
     */
    fun start(context: Context, onHit: (List<VirusScanner.Hit>) -> Unit = {}) {
        val config = ScanScheduleConfig.load(context)
        if (!config.enabled) {
            Log.i(TAG, "轮查未开启，跳过")
            return
        }
        if (job?.isActive == true) {
            Log.i(TAG, "轮查已在运行")
            return
        }

        val appContext = context.applicationContext
        val intervalMs = config.intervalMinutes * 60_000L

        job = scope.launch {
            while (isActive) {
                try {
                    if (VirusDatabase.all.isEmpty()) {
                        VirusDatabase.install(VirusRepository.load(appContext))
                    }
                    val report = VirusScanner.scanAll(appContext, includeSystem = false)
                    lastScanAt = System.currentTimeMillis()
                    Log.i(
                        TAG,
                        "轮查完成：扫描 " + report.scannedApps + "，命中 " + report.hits.size
                    )
                    if (report.hits.isNotEmpty()) {
                        onHit(report.hits)
                    }
                } catch (e: Throwable) {
                    Log.e(TAG, "轮查异常", e)
                }
                delay(intervalMs)
            }
        }
        Log.i(TAG, "轮查已启动，间隔 " + config.intervalMinutes + " 分钟")
    }

    /** 停止轮查 */
    fun stop() {
        job?.cancel()
        job = null
        Log.i(TAG, "轮查已停止")
    }

    /** 按最新配置重启 */
    fun restart(context: Context, onHit: (List<VirusScanner.Hit>) -> Unit = {}) {
        stop()
        start(context, onHit)
    }
}
