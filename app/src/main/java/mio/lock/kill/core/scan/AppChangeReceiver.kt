package mio.lock.kill.core.scan

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mio.lock.kill.MainActivity
import mio.lock.kill.core.virus.VirusDatabase
import mio.lock.kill.core.virus.VirusRepository
import mio.lock.kill.core.virus.VirusResultMapper
import mio.lock.kill.core.virus.VirusScanner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.common.viewmodel.scan.ScanViewModelHolder

/**
 * 安装 / 卸载广播接收器。
 *
 * 实时扫描扫到病毒 → 直接发系统通知（不依赖 UI 事件流）
 */
class AppChangeReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "AppChangeReceiver"
        private const val CHANNEL_ID = "mio_virus_alert"
        private const val NOTIFICATION_ID = 2200

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "病毒扫描警报",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "扫描到病毒时提醒"
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val packageName = intent.data?.schemeSpecificPart ?: return
        val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)

        val vm = ScanViewModelHolder.get()
        if (vm == null) {
            AppLogger.d(TAG, "ScanViewModel not initialized, skip: $packageName")
            return
        }

        if (!vm.uiState.value.isRealtimeOn) {
            AppLogger.d(TAG, "realtime off, skip: $packageName")
            return
        }

        when (action) {
            Intent.ACTION_PACKAGE_ADDED -> {
                if (replacing) return
                AppLogger.i(TAG, "package added: $packageName")
                scanInstalledApp(context, packageName, vm)
            }
            Intent.ACTION_PACKAGE_REMOVED -> {
                if (replacing) return
                AppLogger.i(TAG, "package removed: $packageName")
                vm.onAction(
                    mio.lock.kill.ui.common.viewmodel.scan.ScanViewAction.IgnoreResult(packageName)
                )
            }
        }
    }

    private fun scanInstalledApp(
        context: Context,
        packageName: String,
        vm: mio.lock.kill.ui.common.viewmodel.scan.ScanViewModel
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (VirusDatabase.all.isEmpty()) {
                    VirusDatabase.install(VirusRepository.load(context))
                }
                if (VirusDatabase.all.isEmpty()) {
                    AppLogger.w(TAG, "virus lib empty, skip scan: $packageName")
                    return@launch
                }

                val hit = VirusScanner.check(context, packageName) ?: run {
                    AppLogger.d(TAG, packageName + " is safe")
                    return@launch
                }
                val result = VirusResultMapper.toScanResult(context, hit)
                AppLogger.w(TAG, "realtime hit: " + packageName + " confirmed=" + result.isConfirmedVirus)

                sendVirusNotification(context, result)
            } catch (e: Throwable) {
                AppLogger.e(TAG, "scanInstalledApp error: " + e.message)
            }
        }
    }

    private fun sendVirusNotification(
        context: Context,
        result: mio.lock.kill.ui.common.viewmodel.scan.ScanResult
    ) {
        ensureChannel(context)

        val pi = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = if (result.isConfirmedVirus) {
            "检测到病毒：${result.appName}"
        } else {
            "检测到疑似风险：${result.appName}"
        }

        val text = buildString {
            append("包名：${result.packageName}\n")
            if (result.suspicionPercent >= 100) append("确定病毒")
            else append("疑似度 ${result.suspicionPercent}%")
            append("\n命中：${result.matchedSummary}")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }
}
