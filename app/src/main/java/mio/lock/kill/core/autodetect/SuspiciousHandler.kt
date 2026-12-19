package mio.lock.kill.core.autodetect

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.core.quarantine.QuarantineStore
import mio.lock.kill.ui.common.viewmodel.protect.AutoProtectRecord
import mio.lock.kill.ui.common.viewmodel.protect.AutoProtectRecordStore
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

class SuspiciousHandler(
    context: Context,
    private val soundPlayer: AutoDetectSoundPlayer
) {
    private companion object { const val TAG = "SuspiciousHandler" }

    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var lastReason: String = ""
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("auto_protect_prefs", Context.MODE_PRIVATE)

    fun handle(srcPkg: String, reason: String) {
        if (isWhitelisted(srcPkg)) { AppLogger.i(TAG, "白名单跳过: $srcPkg"); return }
        if (isSystemApp(srcPkg)) { AppLogger.i(TAG, "系统应用跳过: $srcPkg"); return }
        if (isLauncher(srcPkg)) { AppLogger.i(TAG, "桌面跳过: $srcPkg"); return }

        lastReason = reason
        incrementCounter("detected_today")
        AppLogger.w(TAG, "检测到可疑: $srcPkg ($reason)")

        // ============================================================
        // 触发防护的处理顺序
        //
        //   1. 先打掉对方 —— 由 SovereignSuppressor.strike() 完成：
        //        杀同 UID 守护脚本 → 撤无障碍 → 撤悬浮窗 → 强停
        //      顺序不能反，先显示的话它的保活会在半秒内把一切挂回来。
        //
        //   2. 再看前台还有没有别的应用：
        //        有 → 说明是它在作恶，正常提示即可（弹面板让用户处理）
        //        没有 → 可能是我自己抢了焦点，弹「你是否受到威胁」询问
        //
        //   3. 面板显示期间，如果被别人抢了无障碍权限，
        //      startWatchdog 会立即反制（杀脚本 + 关它的无障碍）。
        // ============================================================

        val appName = try {
            val pm = appContext.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(srcPkg, 0)).toString()
        } catch (e: Exception) { srcPkg }

        Thread {
            // ---- 1. 独尊打击 ----
            runCatching {
                val r = mio.lock.kill.core.protect.SovereignSuppressor.strike(appContext, srcPkg)
                AppLogger.w(
                    TAG,
                    "独尊打击 $srcPkg: 杀脚本=" + r.scriptsKilled +
                        " 无障碍=" + r.a11yRemoved +
                        " 悬浮窗=" + r.overlayRevoked +
                        " 强停=" + r.forceStopped
                )
            }.onFailure { AppLogger.e(TAG, "打击失败: " + it.message) }

            // 兜底：即使独尊没开，也要强停
            runCatching {
                mio.lock.kill.core.shell.ShizukuCommandRunner.execute("am force-stop $srcPkg")
                incrementCounter("blocked_today")
            }

            // ---- 2. 判断要不要弹「是否受到威胁」 ----
            // 稍等一下，让对方进程真的死透，前台才会落到桌面或下一个应用
            Thread.sleep(600)

            val fg = currentForegroundPackage()
            val noAppFront = fg.isNullOrBlank() ||
                fg == appContext.packageName ||
                isLauncher(fg)

            AppLogger.i(TAG, "打击后前台=$fg 无App在外=$noAppFront")

            handler.post {
                AutoProtectChoiceOverlay.show(
                    context = appContext,
                    packageName = srcPkg,
                    appName = appName,
                    reason = reason,
                    threatenMode = noAppFront,
                    onChoice = { choice ->
                        handleUserChoice(srcPkg, appName, choice)
                    }
                )
            }
        }.apply { name = "suspicious-handle"; isDaemon = true }.start()
    }

    /**
     * 当前前台包名。
     *
     * 用 dumpsys 而不是 Accessibility 事件缓存，因为这里需要「此刻」的真实状态。
     * 拿不到就返回空串，调用方按「没有应用在前台」处理。
     */
    private fun currentForegroundPackage(): String = runCatching {
        val out = mio.lock.kill.core.shell.ShizukuCommandRunner.execute(
            "dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity"
        ).orEmpty()
        // 形如：topResumedActivity=ActivityRecord{... u0 com.xxx/.MainActivity t123}
        Regex("""\s([a-zA-Z][\w.]*)/[\.\w]+""").find(out)?.groupValues?.get(1).orEmpty()
    }.getOrDefault("")

    private fun handleUserChoice(srcPkg: String, appName: String, choice: AutoProtectChoiceOverlay.Choice) {
        Thread {
            val label = when (choice) {
                AutoProtectChoiceOverlay.Choice.DELETE -> "删除"
                AutoProtectChoiceOverlay.Choice.QUARANTINE -> "隔离"
                AutoProtectChoiceOverlay.Choice.WHITELIST -> "白名单"
                AutoProtectChoiceOverlay.Choice.IGNORE -> "忽略"
            }
            var ok = true
            try {
                when (choice) {
                    AutoProtectChoiceOverlay.Choice.DELETE -> {
                        val r = mio.lock.kill.core.shell.ShizukuCommandRunner.execute("pm uninstall $srcPkg")
                        ok = r?.lowercase()?.contains("success") == true
                    }
                    AutoProtectChoiceOverlay.Choice.QUARANTINE -> {
                        if (isSystemApp(srcPkg) || isLauncher(srcPkg)) { ok = false }
                        else {
                            val r = mio.lock.kill.core.shell.ShizukuCommandRunner.execute("pm disable-user --user 0 $srcPkg")
                            ok = r != null && !r.contains("Error", true)
                            if (ok) {
                                mio.lock.kill.core.shell.ShizukuCommandRunner.execute("am force-stop $srcPkg")
                                QuarantineStore.add(appContext, QuarantineStore.QuarantinedApp(
                                    packageName = srcPkg, appName = appName,
                                    reason = lastReason.ifBlank { "可疑行为" },
                                    quarantinedAt = System.currentTimeMillis()
                                ))
                                mio.lock.kill.core.protect.ProtectQuarantine.sync(appContext)
                            }
                        }
                    }
                    AutoProtectChoiceOverlay.Choice.WHITELIST -> addToWhitelist(srcPkg)
                    AutoProtectChoiceOverlay.Choice.IGNORE -> {}
                }
            } catch (e: Exception) { ok = false }

            runCatching {
                AutoProtectRecordStore.add(appContext, AutoProtectRecord(
                    packageName = srcPkg, appName = appName,
                    reason = lastReason.ifBlank { "可疑行为" },
                    timestamp = System.currentTimeMillis(),
                    success = ok, actionLabels = label, userChoice = choice.name
                ))
            }
        }.start()
    }

    private fun incrementCounter(key: String) {
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    }

    private fun addToWhitelist(pkg: String) {
        val protectPrefs = appContext.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
        val userSet = (protectPrefs.getStringSet("user_whitelist", emptySet()) ?: emptySet()).toMutableSet()
        userSet.add(pkg)
        protectPrefs.edit().putStringSet("user_whitelist", userSet).apply()
        try {
            val builtin = protectPrefs.getStringSet("builtin_whitelist", emptySet()) ?: emptySet()
            MyAccessibilityService.getInstance()?.setWhitelist(builtin + userSet)
        } catch (e: Exception) {}
    }

    fun isWhitelisted(pkg: String): Boolean {
        val p = appContext.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
        val b = p.getStringSet("builtin_whitelist", emptySet()) ?: emptySet()
        val u = p.getStringSet("user_whitelist", emptySet()) ?: emptySet()
        return b.contains(pkg) || u.contains(pkg)
    }

    fun isSystemApp(pkg: String): Boolean {
        return try {
            val info = appContext.packageManager.getApplicationInfo(pkg, 0)
            val f = info.flags
            (f and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 ||
            (f and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        } catch (e: Exception) { true }
    }

    fun isLauncher(pkg: String): Boolean {
        return try {
            val intent = android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_HOME)
            val pm = appContext.packageManager
            val list = if (android.os.Build.VERSION.SDK_INT >= 33)
                pm.queryIntentActivities(intent, android.content.pm.PackageManager.ResolveInfoFlags.of(0))
            else @Suppress("DEPRECATION") pm.queryIntentActivities(intent, 0)
            list.any { it.activityInfo.packageName == pkg }
        } catch (e: Exception) { false }
    }
}
