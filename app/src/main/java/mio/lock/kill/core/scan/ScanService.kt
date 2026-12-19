package mio.lock.kill.core.scan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import mio.lock.kill.MainActivity
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.core.virus.SignatureBaseline
import mio.lock.kill.core.virus.VirusActions
import mio.lock.kill.core.virus.VirusAlertActivity
import mio.lock.kill.core.virus.VirusDatabase
import mio.lock.kill.core.virus.VirusEntry
import mio.lock.kill.core.virus.VirusRepository
import mio.lock.kill.core.virus.VirusResultMapper
import mio.lock.kill.core.virus.VirusScanner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.common.viewmodel.scan.ScanViewModelHolder

/**
 * 实时扫描前台服务。
 *
 * 三道防线：
 *  1. 动态广播：安装或覆盖安装时立即扫描
 *  2. 轮询兜底：广播被系统吞掉时也能发现变化
 *  3. 签名基线：覆盖安装若换了签名，直接判高危
 */
class ScanService : Service() {

    companion object {
        private const val TAG = "ScanService"
        private const val CHANNEL_ID = "mio_realtime_scan"
        private const val NOTIFICATION_ID = 2100

        const val ACTION_START = "mio.lock.kill.action.SCAN_SERVICE_START"
        const val ACTION_STOP = "mio.lock.kill.action.SCAN_SERVICE_STOP"

        fun start(context: Context) {
            val intent = Intent(context, ScanService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScanService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }


    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null
    private val recentlyHandled = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private var lastSnapshot: Map<String, String> = emptyMap()

    private val dynamicReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val pkg = intent.data?.schemeSpecificPart ?: return
            val action = intent.action ?: return
            val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
            AppLogger.i(TAG, "broadcast: " + action + " " + pkg + " replacing=" + replacing)
            when (action) {
                Intent.ACTION_PACKAGE_ADDED,
                Intent.ACTION_PACKAGE_REPLACED -> {
                    // 覆盖安装也要扫描，这是最容易被替换成恶意版本的时机
                    inspectPackage(pkg, replacing)
                }
                Intent.ACTION_PACKAGE_REMOVED -> {
                    if (replacing) return
                    SignatureBaseline.forget(context, pkg)
                    ScanViewModelHolder.get()?.onAction(
                        mio.lock.kill.ui.common.viewmodel.scan.ScanViewAction.IgnoreResult(pkg)
                    )
                }
            }
        }
    }


    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                AppLogger.i(TAG, "ACTION_START")
                startForeground(NOTIFICATION_ID, buildNotification())
                registerDynamicReceiver()
                startPolling()
                return START_STICKY
            }
            ACTION_STOP -> {
                AppLogger.i(TAG, "ACTION_STOP")
                unregisterDynamicReceiver()
                stopPolling()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun registerDynamicReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(dynamicReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(dynamicReceiver, filter)
            }
            AppLogger.i(TAG, "receiver registered")
        } catch (e: Throwable) {
            AppLogger.e(TAG, "register failed: " + e.message)
        }
    }

    private fun unregisterDynamicReceiver() {
        try {
            unregisterReceiver(dynamicReceiver)
        } catch (e: Throwable) {
        }
    }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        lastSnapshot = snapshot()
        AppLogger.i(TAG, "polling started, baseline=" + lastSnapshot.size)

        pollJob = scope.launch {
            while (isActive) {
                delay(5000L)
                try {
                    val current = snapshot()

                    // 新增应用
                    for (pkg in current.keys - lastSnapshot.keys) {
                        AppLogger.i(TAG, "poll: added " + pkg)
                        inspectPackage(pkg, false)
                    }

                    // 签名变化（覆盖安装或被替换）
                    for (pkg in current.keys.intersect(lastSnapshot.keys)) {
                        val now = current[pkg]
                        val before = lastSnapshot[pkg]
                        if (now != null && before != null && now.isNotBlank() && before.isNotBlank() && now != before) {
                            AppLogger.w(TAG, "poll: signature changed " + pkg)
                            inspectPackage(pkg, true)
                        }
                    }

                    // 卸载
                    for (pkg in lastSnapshot.keys - current.keys) {
                        SignatureBaseline.forget(this@ScanService, pkg)
                    }

                    lastSnapshot = current
                } catch (e: Throwable) {
                    AppLogger.e(TAG, "poll error: " + e.message)
                }
            }
        }
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    /** 包名 -> 签名 的快照，用来发现覆盖安装 */
    private fun snapshot(): Map<String, String> {
        return try {
            @Suppress("DEPRECATION")
            packageManager.getInstalledPackages(PackageManager.GET_SIGNING_CERTIFICATES)
                .filter { it.packageName != packageName }
                .associate { pi ->
                    pi.packageName to (VirusDatabase.fingerprint(this, pi)?.certSha256 ?: "")
                }
        } catch (e: Throwable) {
            emptyMap()
        }
    }

    /**
     * 检查单个包。
     *
     * 两类风险：
     *  1. 病毒库命中
     *  2. 签名与基线不一致（覆盖安装被替换）
     *
     * @param replacing 是否为覆盖安装
     */
    private fun inspectPackage(pkg: String, replacing: Boolean) {
        if (pkg == packageName) return

        // 5 秒内去重
        val now = System.currentTimeMillis()
        val last = recentlyHandled[pkg]
        if (last != null && now - last < 5000L) return
        recentlyHandled[pkg] = now
        recentlyHandled.entries.removeAll { now - it.value > 30000L }

        try {
            val fp = VirusDatabase.fingerprint(this, pkg) ?: return

            // 签名基线比对
            val sigChanged = SignatureBaseline.checkAndUpdate(this, pkg, fp.certSha256)

            // 病毒库匹配
            val hit = VirusScanner.check(this, pkg)

            if (hit == null && !sigChanged) {
                AppLogger.d(TAG, pkg + " 安全")
                return
            }

            val result: mio.lock.kill.ui.common.viewmodel.scan.ScanResult

            if (hit != null) {
                // 完整结果，保留提供者 QQ 等字段
                result = VirusResultMapper.toScanResult(this, hit)
            } else {
                // 仅签名变化
                result = mio.lock.kill.ui.common.viewmodel.scan.ScanResult(
                    packageName = pkg,
                    appName = fp.label.ifBlank { pkg },
                    level = 5,
                    isConfirmedVirus = true,
                    matchedViruses = listOf(
                        mio.lock.kill.ui.common.viewmodel.scan.MatchedVirus(
                            virusName = "签名变化",
                            description = "该应用在覆盖安装后签名发生变化，" +
                                "可能已被替换为他人重新打包的版本。",
                            authorQq = "",
                            level = 5
                        )
                    )
                )
            }

            AppLogger.w(
                TAG,
                "risk: " + pkg + " level=" + result.level + " sigChanged=" + sigChanged
            )

            // 悬浮窗提示，处置交给用户决定
            VirusAlertActivity.show(this, result)

            // 同步刷新列表
            ScanViewModelHolder.get()?.onAction(
                mio.lock.kill.ui.common.viewmodel.scan.ScanViewAction.ScanSingleApp(pkg)
            )

            sendVirusNotification(result.appName, pkg, result.level, result.matchedSummary)
        } catch (e: Throwable) {
            AppLogger.e(TAG, "inspectPackage error: " + e.message)
        }
    }

    private fun sendVirusNotification(appName: String, pkg: String, level: Int, matchText: String) {
        ensureChannel()
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val title = (if (level >= 4) "检测到高风险应用：" else "检测到可疑应用：") + appName
        val text = "包名：" + pkg + "\n等级：" + level + " / 5\n命中：" + matchText
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(NOTIFICATION_ID + 1, n)
    }

    private fun buildNotification(): Notification {
        ensureChannel()
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION") Notification.Builder(this)
        }
        return builder
            .setContentTitle("实时防护运行中")
            .setContentText("安装与覆盖安装都会自动检查")
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "实时防护", NotificationManager.IMPORTANCE_LOW).apply {
                description = "实时扫描运行状态"
                setShowBadge(false)
            }
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        stopPolling()
        unregisterDynamicReceiver()
    }
}
