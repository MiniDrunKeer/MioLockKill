package mio.lock.kill.core.protect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 防护事件接收器。
 *
 * 收三类脚本回报：
 *  - GUARD_SUSPECT   ：守护脚本发现弹窗滥用并已击杀宿主，要求弹拦截面板
 *  - REFREEZE        ：隔离区脚本压制成功（有设备所有者时再用 DPM 补一刀）
 *  - RELEASE_LIMIT   ：隔离应用被解冻超过上限，升级为强制删除
 *
 * 性能要点：onReceive 在主线程。所有会碰 Shell 的动作都必须下后台，
 * 否则用户看到的就是"弹窗一出现整个手机卡住"。
 */
class ProtectEventReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val pkg = intent.getStringExtra("pkg")?.trim().orEmpty()
        if (pkg.isBlank()) return

        when (intent.action) {
            ACTION_SUSPECT -> onSuspect(context, pkg, intent.getStringExtra("fg").orEmpty())
            ACTION_REFREEZE -> onRefreeze(context, pkg, intent.getIntExtra("count", 0))
            ACTION_RELEASE_LIMIT -> onReleaseLimit(context, pkg, intent.getIntExtra("count", 0))
        }
    }

    // ============================================================

    /**
     * 弹出拦截面板。
     *
     * 这里只做两件便宜的事：取应用名、显示浮层。
     * 判断系统应用走 PackageManager 本地查询，不碰 Shell。
     */
    private fun onSuspect(context: Context, pkg: String, fg: String) {
        if (pkg == context.packageName) return

        // 系统应用不弹层（PackageManager 本地查询，不碰 Shell）
        if (isSystemApp(context, pkg)) {
            AppLogger.d(TAG, "系统应用，忽略: $pkg")
            return
        }

        val appName = labelOf(context, pkg)
        val reason = if (fg.isNotBlank() && fg != pkg) {
            "前台 $fg 上出现整屏悬浮层"
        } else {
            "检测到整屏悬浮层或系统拦截弹窗"
        }

        AppLogger.w(TAG, "suspect: $pkg ($appName) $reason")

        // 先弹面板，用户立刻能看到
        ProtectOverlay.show(context, pkg, appName, reason, "guard")

        // 通知和分析都放后台
        val app = context.applicationContext
        background {
            runCatching { ProtectNotifier.notifySuspect(app, pkg, appName) }
        }
    }

    private fun onRefreeze(context: Context, pkg: String, count: Int) {
        AppLogger.i(TAG, "refreeze $pkg (第 $count 次)")
        if (!FreezeAbility.isDeviceOwner(context)) return

        // DPM 调用也可能慢，放后台
        val app = context.applicationContext
        background {
            runCatching { FreezeAbility.freeze(app, pkg) }
        }
    }

    private fun onReleaseLimit(context: Context, pkg: String, count: Int) {
        AppLogger.w(TAG, "$pkg 反复解冻 ${count} 次，强制删除")
        val app = context.applicationContext
        background {
            val r = SuspectActions.onBreakLimit(app, pkg, count)
            AppLogger.i(TAG, "limit uninstall -> ok=${r.ok} ${r.message}")
            runCatching {
                ProtectNotifier.notifyLimit(app, pkg, labelOf(app, pkg), count, r.ok)
            }
        }
    }

    // ============================================================

    private fun background(block: () -> Unit) {
        Thread(block, "protect-event").apply { isDaemon = true }.start()
    }

    private fun isSystemApp(context: Context, pkg: String): Boolean = runCatching {
        val ai = context.packageManager.getApplicationInfo(pkg, 0)
        (ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 ||
            (ai.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    }.getOrDefault(true)

    private fun labelOf(context: Context, pkg: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    companion object {
        private const val TAG = "ProtectEventReceiver"

        const val ACTION_SUSPECT = ProtectGuard.ACTION_SUSPECT
        const val ACTION_REFREEZE = ProtectQuarantine.ACTION_REFREEZE
        const val ACTION_RELEASE_LIMIT = ProtectQuarantine.ACTION_RELEASE_LIMIT
    }
}
