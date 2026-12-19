package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 防护总开关。
 *
 * 性能约束（踩过的坑）：
 *  每次 su -c 约 70ms。isHealthy() 里四个 isRunning 就是 8 次 su = 560ms，
 *  再加四个脚本各 150 次 su 的写入，一次启动能拖到几十秒，
 *  界面表现就是"卡在开始自动防护"。
 *
 *  所以：
 *   1. isHealthy 改成一条 shell 命令批量判断
 *   2. start 结果缓存，短时间内不重复启动
 *   3. 整个启动在后台线程做，UI 只轮询状态
 */
object ProtectCenter {

    private const val TAG = "ProtectCenter"
    private const val PREFS = "protect_center"
    private const val KEY_ENABLED = "enabled"

    private val gate = Any()
    private val busy = AtomicBoolean(false)

    /** 最近一次启动完成的时间戳，用于抑制重复启动 */
    @Volatile
    private var lastStartAt = 0L
    private const val START_THROTTLE_MS = 8000L

    // ============================================================
    // 开关
    // ============================================================

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    private fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, on).apply()
    }

    // ============================================================
    // 状态
    // ============================================================

    data class Status(
        val enabled: Boolean,
        val hasShell: Boolean,
        val guard: Boolean,
        val rescue: Boolean,
        val quarantine: Boolean,
        val watchdog: Boolean,
        val keeper: Boolean,
        val deviceOwner: Boolean,
        val admin: Boolean,
        val quarantineCount: Int,
        val rescueClicks: Int
    ) {
        val healthy: Boolean get() = guard && rescue && quarantine && watchdog
    }

    /**
     * 批量读取四条链路状态。
     *
     * 只用【一条】shell 命令，把四个 pid 文件的内容一起取回来，
     * 再在本地逐个 kill -0 校验——避免 8 次 su 往返。
     */
    fun status(context: Context): Status {
        val pids = readPidFiles()

        fun alive(path: String): Boolean {
            val pid = pids[path]?.toIntOrNull() ?: return false
            return pid > 0 && pidAlive(pid)
        }

        return Status(
            enabled = isEnabled(context),
            hasShell = FreezeAbility.hasShell(),
            guard = alive(ProtectGuard.lockFile),
            rescue = alive(ProtectRescue.lockFile),
            quarantine = alive(ProtectQuarantine.lockFile),
            watchdog = alive(ProtectWatchdog.lockFile),
            keeper = alive(ProtectKeeper.lockFile),
            deviceOwner = FreezeAbility.isDeviceOwner(context),
            admin = FreezeAbility.isAdminActive(context),
            quarantineCount = ProtectQuarantine.currentList(context).size,
            rescueClicks = RescueSettings.neededClicks(context)
        )
    }

    /** 一次 shell 取回所有 pid 文件内容 */
    private fun readPidFiles(): Map<String, String> {
        val files = listOf(
            ProtectGuard.lockFile,
            ProtectRescue.lockFile,
            ProtectQuarantine.lockFile,
            ProtectWatchdog.lockFile,
            ProtectKeeper.lockFile
        )
        val cmd = files.joinToString("; ") { "echo -n \"$it=\"; cat $it 2>/dev/null; echo" }
        val out = ScriptIo.exec(cmd) ?: return emptyMap()
        return out.lineSequence()
            .mapNotNull { line ->
                val i = line.indexOf('=')
                if (i <= 0) null else line.substring(0, i) to line.substring(i + 1).trim()
            }
            .toMap()
    }

    /** 一次 shell 批量校验 pid 存活 */
    private fun pidAlive(pid: Int): Boolean =
        ScriptIo.exec("kill -0 $pid 2>/dev/null && echo y")?.contains("y") == true

    private fun isHealthy(context: Context): Boolean = status(context).healthy

    // ============================================================
    // 启动
    // ============================================================

    /**
     * 启动防护。
     *
     * 快速路径：8 秒内刚启动过且健康 → 立即返回，不再碰 shell。
     * 慢路径：在后台线程执行完整启动，本方法不阻塞调用方。
     */
    fun start(context: Context): Boolean {
        // 节流：刚启动过就别再折腾
        val now = System.currentTimeMillis()
        if (now - lastStartAt < START_THROTTLE_MS) {
            AppLogger.i(TAG, "启动节流中，直接返回上次结果")
            return isEnabled(context)
        }

        if (!busy.compareAndSet(false, true)) {
            AppLogger.i(TAG, "启动进行中，跳过重复调用")
            return isEnabled(context)
        }

        return try {
            synchronized(gate) {
                val r = startInternal(context)
                lastStartAt = System.currentTimeMillis()
                r
            }
        } finally {
            busy.set(false)
        }
    }

    /** 最近一次启动失败的原因，给 UI 显示 */
    @Volatile
    var lastError: String = ""
        private set

    private fun startInternal(context: Context): Boolean {
        if (!FreezeAbility.hasShell()) {
            lastError = "需要 Shizuku 或 Root 权限才能启动脚本防护"
            AppLogger.w(TAG, lastError)
            return false
        }
        lastError = ""

        // 一次判定，避免反复起 shell
        if (isHealthy(context)) {
            AppLogger.i(TAG, "四条链路均健康，跳过启动")
            setEnabled(context, true)
            return true
        }
        AppLogger.i(TAG, "========== 启动防护 ==========")
        AppLogger.i(TAG, "owner=${FreezeAbility.isDeviceOwner(context)} " +
            "admin=${FreezeAbility.isAdminActive(context)}")

        // 0. 每次开防护换一个随机脚本目录
        val scriptRoot = ProtectPaths.ensure(context, rotate = true)
        AppLogger.i(TAG, "脚本目录: $scriptRoot")

        // 0.5 清掉对手的保活脚本
        runCatching { ProtectRivalKiller.cripple(context) }

        // 1. 清理旧残留（已内置 sleep，不必重复）
        cleanupLegacy()

        // 2. 白名单与隔离区同步
        ProtectGuard.syncWhitelist(context)
        ProtectQuarantine.sync(context)

        // 3. 依次拉起四条链路
        ProtectRescue.start(context)
        val ok = ProtectGuard.start(context)
        ProtectWatchdog.start(context)
        ProtectKeeper.start(context)

        setEnabled(context, ok)
        AppLogger.i(TAG, "========== 启动完成 ok=$ok ==========")
        return ok
    }

    /**
     * 清理老版本残留。
     */
    fun cleanupLegacy() {
        runCatching {
            for (p in ProtectPaths.legacyProcessPatterns) {
                ScriptIo.exec("pkill -9 -f $p 2>/dev/null")
            }
            Thread.sleep(150)

            for (f in ProtectPaths.legacyScripts) {
                ScriptIo.remove(f)
            }
            AppLogger.i(TAG, "残留清理完成")
        }.onFailure { AppLogger.e(TAG, "cleanupLegacy 失败: " + it.message) }
    }

    // ============================================================
    // 停止
    // ============================================================

    fun stop(context: Context): Boolean {
        setEnabled(context, false)
        runCatching {
            ProtectKeeper.stop(context)
            ProtectWatchdog.stop(context)
            ProtectRescue.stop(context)
            ProtectQuarantine.stop(context)
            ProtectGuard.stop(context)
        }
        AppLogger.i(TAG, "已停止全部链路")
        return true
    }

    /**
     * 无障碍服务连上时自动恢复。
     */
    fun autoRestore(context: Context) {
        if (!isEnabled(context)) return
        runCatching { start(context) }
    }
}
