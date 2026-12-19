package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 覆盖层被拦截检测与自愈。
 *
 * 完整对抗流程：
 *  1. 浮层挂上后持续监测窗口层级
 *  2. 一旦发现被别人的浮窗压住，立刻重新覆盖（最多重试 3 次）
 *  3. 3 次都失败 → 有设备所有者就 DPM 冻结抢占者；
 *     没有就把它加入压制列表，交给隔离脚本持续压制
 *  4. 系统应用一律放行，不冻结不压制
 */
object OverlayBlockDetector {

    private const val TAG = "OverlayBlockDetector"

    /** 连续失败多少次判定为被拦截 */
    private const val FAIL_THRESHOLD = 3

    /** 压制列表（存 SharedPreferences） */
    private const val PREFS = "protect_override"
    private const val KEY_SUPPRESS = "suppress_packages"

    private var failCount = 0
    private var lastCovering: String? = null

    // ============================================================
    // 覆盖监测主循环
    // ============================================================

    /**
     * 检查我们的浮层是否被压住，是的话尝试重新覆盖。
     *
     * @param retry 重新覆盖的动作，返回是否成功
     * @param onSuppressed 判定失败后的处置回调
     */
    fun checkAndReclaim(
        context: Context,
        retry: () -> Boolean,
        onSuppressed: (String) -> Unit
    ) {
        val snap = OverlayTopology.snapshot(context)

        // 我们已经在最上层，无事发生
        if (snap.selfOnTop) {
            if (failCount > 0) {
                AppLogger.i(TAG, "浮层已回到最上层，计数清零")
                failCount = 0
                lastCovering = null
            }
            return
        }

        // 没人在盖我们（比如回到桌面了），不算失败
        val covering = snap.coveringPackage
        if (covering == null) {
            if (failCount > 0) {
                AppLogger.i(TAG, "覆盖者已消失，计数清零")
                failCount = 0
                lastCovering = null
            }
            return
        }

        AppLogger.w(TAG, "浮层被 $covering 压住，尝试重新覆盖")

        // 先修无障碍，这是对手最先拆的东西
        restoreAccessibilityService(context)

        // 重新覆盖，最多 3 次
        repeat(FAIL_THRESHOLD) { i ->
            val ok = runCatching { retry() }.getOrDefault(false)
            if (ok) {
                // 覆盖后立刻验证是否真的到最上层
                val after = OverlayTopology.snapshot(context)
                if (after.selfOnTop) {
                    AppLogger.i(TAG, "第 ${i + 1} 次重新覆盖成功")
                    failCount = 0
                    lastCovering = null
                    return
                }
            }
            failCount++
            AppLogger.w(TAG, "第 ${i + 1} 次重新覆盖失败 ($failCount/$FAIL_THRESHOLD)")
            // 每轮重试前高频抢占无障碍，对标对手 0.25 秒的频率
            seizeAccessibility(context)
        }

        // 三次都失败
        lastCovering = covering
        AppLogger.w(TAG, "连续 $FAIL_THRESHOLD 次覆盖失败，开始处置 $covering")

        // 系统应用放行
        if (OverlayTopology.isDesktopOrSystem(context, covering) ||
            FreezeAbility.isSystemApp(context, covering)
        ) {
            AppLogger.w(TAG, "$covering 是系统/桌面应用，放行")
            failCount = 0
            return
        }

        if (!isActionable(context, covering)) {
            AppLogger.w(TAG, "$covering 不在可处置范围")
            failCount = 0
            return
        }

        failCount = 0
        onSuppressed(covering)
    }

    // ============================================================
    // 处置
    // ============================================================

    /**
     * 处置抢占者。
     *
     * 有设备所有者 → DPM 冻结（最硬，第三方 pm enable 解不开）
     * 没有 → 加入压制列表，交给脚本持续压制
     */
    fun handleSuppressed(context: Context, pkg: String): String {
        val label = appLabel(context, pkg)

        if (FreezeAbility.isSystemApp(context, pkg)) {
            return "$label 是系统应用，已放行"
        }

        FreezeAbility.forceStop(pkg)
        restoreAccessibilityService(context)

        return if (FreezeAbility.isDeviceOwner(context)) {
            // 设备所有者：直接 DPM 隐藏
            val ok = FreezeAbility.freeze(context, pkg)
            AppLogger.w(TAG, "设备所有者冻结 $pkg ok=$ok")
            if (ok) "$label 正在拦截，已用设备所有者冻结"
            else "$label 正在拦截，冻结失败请手动处理"
        } else {
            // 没有 owner：加入压制列表
            addToSuppress(context, pkg)
            AppLogger.w(TAG, "已把 $pkg 加入压制列表")
            "$label 正在拦截，已加入压制名单"
        }
    }

    fun addToSuppress(context: Context, pkg: String) {
        runCatching {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val set = (p.getStringSet(KEY_SUPPRESS, emptySet()) ?: emptySet()).toMutableSet()
            set.add(pkg)
            p.edit().putStringSet(KEY_SUPPRESS, set).apply()
        }
        // 同步给隔离区脚本，让它持续压制
        runCatching { ProtectQuarantine.sync(context) }
    }

    fun suppressList(context: Context): Set<String> =
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_SUPPRESS, emptySet()) ?: emptySet()
        }.getOrDefault(emptySet())

    fun removeFromSuppress(context: Context, pkg: String) {
        runCatching {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val set = (p.getStringSet(KEY_SUPPRESS, emptySet()) ?: emptySet()).toMutableSet()
            set.remove(pkg)
            p.edit().putStringSet(KEY_SUPPRESS, set).apply()
        }
    }

    // ============================================================
    // 无障碍服务自愈
    // ============================================================

    /**
     * 把本应用的无障碍服务写回去，并剔除正在盖我们的抢占项。
     */
    fun restoreAccessibilityService(context: Context): Boolean {
        val self = context.packageName + "/" + SELF_SERVICE_CLASS

        val current = runShell("settings get secure enabled_accessibility_services")
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "null" }
            ?: ""

        val items = current.split(0x3A.toChar())
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val hasSelf = items.any { it.equals(self, ignoreCase = true) }

        // 只剔除正在覆盖我们的那个，不误伤其他无障碍服务
        val covering = OverlayTopology.snapshot(context).coveringPackage
        val kept = if (covering == null) items
        else items.filterNot { it.substringBefore(0x2F.toChar()).trim() == covering }

        if (hasSelf && kept.size == items.size) {
            runShell("settings put secure accessibility_enabled 1")
            return true
        }

        val merged = (if (hasSelf) kept else kept + self).distinct().joinToString(":")
        runShell("settings put secure enabled_accessibility_services '$merged'")
        runShell("settings put secure accessibility_enabled 1")

        val after = runShell("settings get secure enabled_accessibility_services")?.trim() ?: ""
        val ok = after.contains(self, ignoreCase = true)
        AppLogger.i(TAG, "写回无障碍 ok=$ok")
        return ok
    }

    /**
     * 高频抢占无障碍。
     *
     * 对手每 0.25 秒写一次，单次写入必被覆盖。
     * 这里写得更密（0.12 秒一轮，最多 8 轮 ≈ 1 秒），并每轮校验，
     * 抢到就停，抢不到继续。
     *
     * 只占用很短时间，不常驻，避免拖慢设备。
     *
     * @return 是否夺回
     */
    fun seizeAccessibility(context: Context): Boolean {
        val self = context.packageName + "/" + SELF_SERVICE_CLASS

        repeat(8) { round ->
            // 每轮重新读，对手可能刚好写了一次
            val cur = runShell("settings get secure enabled_accessibility_services")
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it != "null" }
                ?: ""

            val items = cur.split(0x3A.toChar())
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            // 只保留自己和系统输入法一类，剔除对手
            val rival = OverlayTopology.snapshot(context).coveringPackage
            val kept = if (rival == null) items
            else items.filterNot { it.substringBefore(0x2F.toChar()).trim() == rival }

            val hasSelf = kept.any { it.equals(self, ignoreCase = true) }
            val merged = (if (hasSelf) kept else kept + self).distinct().joinToString(":")

            runShell("settings put secure enabled_accessibility_services '$merged'")
            runShell("settings put secure accessibility_enabled 1")

            // 立刻校验
            val after = runShell("settings get secure enabled_accessibility_services")?.trim() ?: ""
            if (after.contains(self, ignoreCase = true)) {
                AppLogger.i(TAG, "第 ${round + 1} 轮夺回无障碍成功")
                return true
            }

            // 对手还在写，稍等一下再试
            runCatching { Thread.sleep(120L) }
        }

        AppLogger.w(TAG, "8 轮仍未能夺回无障碍")
        return false
    }

    // ============================================================
    // 工具
    // ============================================================

    fun appLabel(context: Context, pkg: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun runShell(cmd: String): String? = runCatching {
        ShizukuCommandRunner.execute(cmd) ?: ShizukuCommandRunner.executeAsRoot(cmd)
    }.getOrNull()

    private fun isActionable(context: Context, pkg: String): Boolean {
        if (pkg == context.packageName) return false
        val wl = runCatching {
            context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
                .getStringSet("user_whitelist", emptySet()) ?: emptySet()
        }.getOrDefault(emptySet())
        if (pkg in wl) return false
        if (pkg in PROTECTED_PKGS) return false
        return true
    }

    private const val SELF_SERVICE_CLASS = "mio.lock.kill.MyAccessibilityService"

    private val PROTECTED_PKGS = setOf(
        "moe.shizuku.privileged.api",
        "rikka.shizuku"
    )
}
