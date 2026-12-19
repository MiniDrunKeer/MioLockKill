package mio.lock.kill.core.protect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 救援脚本的接应点。
 *
 * 收到广播后【不跳转任何界面】，直接让无障碍服务弹拦截面板。
 *
 * 性能要点：onReceive 跑在主线程，只有 10 秒预算。
 * 这里不能同步调 ProtectCenter.start()（几十条 Shell 命令），
 * 所以先弹面板，链路恢复丢后台。
 */
class RescueTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return

        val pkg = intent.getStringExtra("pkg")?.trim().orEmpty()
        ProtectLog.log(context, "RX", "收到救援广播 pkg=$pkg action=${intent.action}")

        showPanel(context, pkg)

        val app = context.applicationContext
        Thread {
            runCatching { ProtectCenter.start(app) }
                .onFailure { ProtectLog.log(app, "RX", "链路恢复失败: " + it.message) }
        }.apply { name = "rescue-restore"; isDaemon = true }.start()
    }

    /**
     * 显示处置面板。
     *
     * 分两种情况：
     *
     *   ① 前台有明确的可疑应用  → 原来的完整面板
     *      （强制删除 / 隔离 / 选择应用 / 稍后处理）
     *
     *   ② 前台没有应用（空、桌面、系统应用、自己）
     *      → 「你是否遇到危险？」面板
     *      只有两个按钮：选择可疑应用 / 忽略
     *
     *   第二种情况说明用户按了组合键求助，但此刻抓不到明确目标 ——
     *   可能对方已经把自己藏起来，或者锁机层是独立悬浮窗。
     *   这时不能盲目处置，让用户自己指认。
     */
    private fun showPanel(context: Context, pkg: String) {
        val self = context.packageName

        // ---- 目标无效：自己 / 空 / 桌面 / 系统应用 ----
        val invalid = pkg.isBlank() ||
            pkg == self ||
            pkg.startsWith(self + ".") ||
            isLauncherOrSystem(context, pkg)

        if (invalid) {
            ProtectLog.log(context, "RX", "无可处置目标（pkg=$pkg），显示「你是否遇到危险？」")
            ProtectOverlay.showDanger(context)
            return
        }

        ProtectLog.log(context, "RX", "调 ProtectOverlay.show($pkg)")
        ProtectOverlay.show(
            context = context,
            pkg = pkg,
            appName = labelOf(context, pkg),
            reason = "通过音量键手动唤起",
            source = "rescue"
        )
        ProtectLog.log(
            context, "RX",
            "show() 返回, isShowing=${ProtectOverlay.isShowing()}"
        )
    }

    /** 桌面或系统应用：不算可处置目标 */
    private fun isLauncherOrSystem(context: Context, pkg: String): Boolean {
        if (pkg.isBlank()) return true
        if (FreezeAbility.isSystemApp(context, pkg)) return true
        return runCatching {
            val i = android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_HOME)
            val pm = context.packageManager
            val list = if (android.os.Build.VERSION.SDK_INT >= 33)
                pm.queryIntentActivities(
                    i, android.content.pm.PackageManager.ResolveInfoFlags.of(0)
                )
            else @Suppress("DEPRECATION") pm.queryIntentActivities(i, 0)
            list.any { it.activityInfo.packageName == pkg }
        }.getOrDefault(false)
    }

    private fun labelOf(context: Context, pkg: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)
}
