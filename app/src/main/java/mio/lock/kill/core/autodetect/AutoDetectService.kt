package mio.lock.kill.core.autodetect

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class AutoDetectService : Service() {

    companion object {
        private const val CHANNEL_ID = "auto_detect"
        private const val NOTIF_ID = 4001
        private const val TAG = "AutoDetectService"
        private const val POLL_INTERVAL_MS = 400L

        private var instance: AutoDetectService? = null

        @Volatile
        var isRunning: Boolean = false
            private set

        @JvmStatic
        fun onOverlayDetected(context: Context, pkg: String, reason: String) {
            instance?.handleOverlayDetected(pkg, reason)
        }

        @JvmStatic
        fun start(context: Context) {
            try {
                val intent = Intent(context, AutoDetectService::class.java)
                context.startService(intent)
            } catch (e: Exception) {
                AppLogger.e(TAG, "start() 异常: ${e.message}")
            }
        }

        @JvmStatic
        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, AutoDetectService::class.java))
            } catch (e: Exception) {
                AppLogger.e(TAG, "stop() 异常: ${e.message}")
            }
        }
    }

    private var scheduler: ScheduledExecutorService? = null
    private lateinit var prefs: android.content.SharedPreferences
    private var hasShizuku = false

    private lateinit var volumeDetector: VolumeChangeDetector
    private lateinit var wallpaperDetector: WallpaperChangeDetector
    private lateinit var soundPlayer: AutoDetectSoundPlayer
    private lateinit var suspiciousHandler: SuspiciousHandler

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        instance = this
        prefs = getSharedPreferences("auto_protect_prefs", Context.MODE_PRIVATE)
        hasShizuku = ShizukuCommandRunner.checkAvailable()

        volumeDetector = VolumeChangeDetector()
        wallpaperDetector = WallpaperChangeDetector(this)
        wallpaperDetector.init()
        soundPlayer = AutoDetectSoundPlayer(this)
        soundPlayer.init()
        suspiciousHandler = SuspiciousHandler(this, soundPlayer)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isRunning = true
        startForeground(NOTIF_ID, buildNotification())
        startPolling()
        return START_STICKY
    }

    private fun startPolling() {
        if (scheduler != null) return
        scheduler = Executors.newSingleThreadScheduledExecutor()
        scheduler?.scheduleWithFixedDelay(
            { pollOnce() }, 0L, POLL_INTERVAL_MS, TimeUnit.MILLISECONDS
        )
    }

    private fun pollOnce() {
        try {
            if (prefs.getBoolean("detect_volume", true) && hasShizuku) {
                volumeDetector.detect(
                    selfPackage = packageName,
                    isWhitelisted = { suspiciousHandler.isWhitelisted(it) },
                    isSystemApp = { suspiciousHandler.isSystemApp(it) },
                    onDetected = { pkg, reason -> suspiciousHandler.handle(pkg, reason) }
                )
            }
            if (prefs.getBoolean("detect_wallpaper", true)) {
                wallpaperDetector.detect(
                    selfPackage = packageName,
                    getForegroundPackage = {
                        try { MyAccessibilityService.getInstance()?.getCurrentForegroundPackage() } catch (e: Exception) { null }
                    },
                    isWhitelisted = { suspiciousHandler.isWhitelisted(it) },
                    isSystemApp = { suspiciousHandler.isSystemApp(it) },
                    onDetected = { pkg, reason -> suspiciousHandler.handle(pkg, reason) }
                )
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "轮询异常: ${e.message}")
        }
    }

    private fun handleOverlayDetected(pkg: String, reason: String) {
        try { suspiciousHandler.handle(pkg, reason) } catch (e: Exception) {}
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "自动防护", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("自动防护运行中")
            .setContentText("正在检测可疑行为")
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        instance = null
        scheduler?.shutdown()
        scheduler = null
        soundPlayer.release()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
