package mio.lock.kill.core.scan

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import mio.lock.kill.R
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.common.viewmodel.scan.ScanResult

object VirusAlertOverlay {

    private const val TAG = "VirusAlertOverlay"

    private var currentView: View? = null
    private var windowManager: WindowManager? = null

    fun canDrawOverlays(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun requestPermission(context: Context) {
        AppLogger.i(TAG, "requestPermission: 跳转设置页")
        if (canDrawOverlays(context)) {
            AppLogger.i(TAG, "requestPermission: 已有权限，跳过")
            return
        }
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Throwable) {
            AppLogger.e(TAG, "requestPermission 失败: ${e.message}")
        }
    }

    fun show(context: Context, result: ScanResult) {
        AppLogger.i(TAG, "show: 被调用 pkg=${result.packageName} confirmed=${result.isConfirmedVirus} percent=${result.suspicionPercent}")

        val hasPermission = canDrawOverlays(context)
        AppLogger.i(TAG, "show: canDrawOverlays=$hasPermission")

        if (!hasPermission) {
            AppLogger.w(TAG, "show: 无悬浮窗权限，跳过")
            return
        }

        dismiss()
        AppLogger.i(TAG, "show: 已清理旧悬浮窗")

        try {
            AppLogger.i(TAG, "show: 开始创建")
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            windowManager = wm
            AppLogger.i(TAG, "show: 拿到 WindowManager")

            val view = LayoutInflater.from(context).inflate(R.layout.overlay_virus_alert, null)
            currentView = view
            AppLogger.i(TAG, "show: inflate 成功")

            val tvTitle = view.findViewById<TextView>(R.id.tvOverlayTitle)
            val tvPkg = view.findViewById<TextView>(R.id.tvOverlayPackage)
            val tvSummary = view.findViewById<TextView>(R.id.tvOverlaySummary)
            val btnClose = view.findViewById<Button>(R.id.btnOverlayClose)

            AppLogger.i(TAG, "show: findViewById tvTitle=$tvTitle tvPkg=$tvPkg tvSummary=$tvSummary btnClose=$btnClose")

            if (tvTitle == null || tvPkg == null || tvSummary == null || btnClose == null) {
                AppLogger.e(TAG, "show: 布局 id 找不到，检查 overlay_virus_alert.xml")
                return
            }

            tvTitle.text = if (result.isConfirmedVirus) "检测到病毒：${result.appName}"
                           else "检测到疑似风险：${result.appName}"
            tvPkg.text = "包名：${result.packageName}"
            tvSummary.text = buildString {
                append("疑似度：")
                append(if (result.suspicionPercent >= 100) "确定病毒" else "${result.suspicionPercent}%")
                if (result.matchedSummary.isNotEmpty()) {
                    append("\n命中：${result.matchedSummary}")
                }
            }

            btnClose.setOnClickListener { dismiss() }

            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
            }
            AppLogger.i(TAG, "show: type=$type")

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = 100
            }
            AppLogger.i(TAG, "show: params 构造完成，准备 addView")

            wm.addView(view, params)
            AppLogger.i(TAG, "show: ✅ addView 成功，悬浮窗已显示")
        } catch (e: Throwable) {
            AppLogger.e(TAG, "show: ❌ 失败 ${e.javaClass.simpleName}: ${e.message}")
            AppLogger.e(TAG, "show: 堆栈\n${e.stackTraceToString()}")
        }
    }

    fun dismiss() {
        try {
            val view = currentView ?: return
            AppLogger.i(TAG, "dismiss: 移除旧悬浮窗")
            windowManager?.removeView(view)
            currentView = null
            windowManager = null
        } catch (e: Throwable) {
            AppLogger.e(TAG, "dismiss 失败: ${e.message}")
        }
    }
}
