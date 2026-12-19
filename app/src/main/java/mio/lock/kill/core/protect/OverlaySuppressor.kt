package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 压制覆盖弹窗的应用。
 *
 * 参考 latools 的做法：不跟它比层级，直接断它的能力。
 *   1. 撤销悬浮窗权限（appops SYSTEM_ALERT_WINDOW deny）
 *   2. 撤销无障碍服务（从 enabled_accessibility_services 里剔除）
 *   3. 杀掉它的保活脚本进程
 *   4. 删掉它的保活脚本文件
 *   5. 最后才强停
 *
 * 顺序很重要：先撤能力，它就无法再自动恢复覆盖；
 * 先杀进程的话，保活脚本会立刻把它拉起来。
 */
object OverlaySuppressor {

    private const val TAG = "OverlaySuppressor"

    /**
     * 压制被检测为「盖住我们弹窗」的应用。
     *
     * @return 是否执行了有效压制
     */
    fun suppress(context: Context, pkg: String): Boolean {
        if (pkg.isBlank()) return false
        if (pkg == context.packageName) return false

        // 系统应用和桌面不动
        if (OverlayTopology.isDesktopOrSystem(context, pkg) ||
            FreezeAbility.isSystemApp(context, pkg)
        ) {
            AppLogger.w(TAG, "$pkg 是系统/桌面应用，跳过压制")
            return false
        }

        AppLogger.w(TAG, "开始压制 $pkg")

        // 1. 撤悬浮窗权限 —— 它就没法再盖了
        val revokedOverlay = revokeOverlay(context, pkg)

        // 2. 撤无障碍 —— 防止它用无障碍浮层
        val revokedA11y = revokeAccessibility(context, pkg)

        // 3. 杀保活脚本
        val killedScripts = killKeepAlive(pkg)

        // 4. 强停
        FreezeAbility.forceStop(pkg)

        val ok = revokedOverlay || revokedA11y || killedScripts
        AppLogger.w(
            TAG,
            "压制完成 overlay=$revokedOverlay a11y=$revokedA11y scripts=$killedScripts"
        )
        return ok
    }

    // ============================================================
    // 1. 撤销悬浮窗权限
    // ============================================================

    private fun revokeOverlay(context: Context, pkg: String): Boolean {
        val cmds = listOf(
            "appops set $pkg SYSTEM_ALERT_WINDOW deny",
            // 部分 ROM 还需要一并撤销「显示在其他应用上层」的特殊权限
            "appops set $pkg SYSTEM_ALERT_WINDOW default"
        )
        var ok = false
        for (c in cmds) {
            val r = runShell(c)
            if (r != null) ok = true
        }

        // 校验是否真的变成了 deny
        val after = runShell("appops get $pkg SYSTEM_ALERT_WINDOW")
        val denied = after?.contains("deny", ignoreCase = true) == true
        AppLogger.i(TAG, "撤销悬浮窗 $pkg -> $denied ($after)")
        return denied || ok
    }

    // ============================================================
    // 2. 撤销无障碍服务
    // ============================================================

    private fun revokeAccessibility(context: Context, pkg: String): Boolean {
        val cur = runShell("settings get secure enabled_accessibility_services")
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "null" }
            ?: return false

        val items = cur.split(0x3A.toChar()).map { it.trim() }.filter { it.isNotEmpty() }
        val kept = items.filterNot { it.substringBefore(0x2F.toChar()).trim() == pkg }

        if (kept.size == items.size) {
            AppLogger.i(TAG, "$pkg 不在无障碍列表里")
            return false
        }

        val merged = kept.joinToString(":")
        runShell("settings put secure enabled_accessibility_services '${merged}'")
        if (merged.isEmpty()) {
            runShell("settings put secure accessibility_enabled 0")
        }
        AppLogger.i(TAG, "已从无障碍列表移除 $pkg，剩余 ${kept.size} 项")
        return true
    }

    // ============================================================
    // 3. 杀保活脚本
    // ============================================================

    /**
     * 找出属于该应用的保活脚本进程并杀掉。
     *
     * 判定依据：进程 cmdline 里包含该包名，
     * 或者是常见保活脚本特征但父进程指向该应用。
     */
    private fun killKeepAlive(pkg: String): Boolean {
        val script = "for p in /proc/[0-9]*; do " +
                "c=\$(tr '\\0' ' ' < \$p/cmdline 2>/dev/null); " +
                "case \"\$c\" in *$pkg*) " +
                "kill -9 \${p#/proc/} 2>/dev/null; echo \"killed \${p#/proc/}\";; esac; " +
                "done"

        val out = runShell(script)
        val hit = out?.contains("killed") == true
        if (hit) {
            AppLogger.w(TAG, "已终止 $pkg 的保活进程: $out")
        }

        // 顺手清掉它在 /data/local/tmp 下以自己包名命名的脚本
        runShell("rm -f /data/local/tmp/*$pkg*.sh 2>/dev/null")
        runShell("rm -rf /data/local/tmp/.*$pkg* 2>/dev/null")

        return hit
    }

    private fun runShell(cmd: String): String? = runCatching {
        ShizukuCommandRunner.execute(cmd) ?: ShizukuCommandRunner.executeAsRoot(cmd)
    }.getOrNull()
}
