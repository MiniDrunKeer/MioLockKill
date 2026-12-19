package mio.lock.kill.core.virus

import android.content.Context
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 病毒处置动作。
 *
 * 统一走 Shell 通道：优先进程内 Shell（Shizuku / Stellar），回落 Root。
 * 所有动作都做了短超时与结果容错，避免单个失败卡住整条链路。
 */
object VirusActions {

    private const val TAG = "VirusActions"

    /** 处置方式 */
    const val ACTION_KILL = "kill"
    const val ACTION_FREEZE = "freeze"
    const val ACTION_WARN = "warn"

    private const val WAIT_MS = 4000L

    // ============================================================
    // 通道
    // ============================================================

    private fun run(cmd: String): String? {
        // 1. 进程内 Shell（Shizuku / Stellar）
        if (ShizukuCommandRunner.checkAvailable()) {
            val r = ShizukuCommandRunner.execute(cmd)
            AppLogger.i(TAG, "shell: $cmd -> ${r?.take(80)}")
            return r
        }
        // 2. Root
        if (ShizukuCommandRunner.isRootAvailable()) {
            val r = ShizukuCommandRunner.executeAsRoot(cmd)
            AppLogger.i(TAG, "root: $cmd -> ${r?.take(80)}")
            return r
        }
        AppLogger.w(TAG, "无可用 Shell 通道")
        return null
    }

    /** 是否有可用提权通道 */
    fun hasShell(): Boolean =
        ShizukuCommandRunner.checkAvailable() || ShizukuCommandRunner.isRootAvailable()

    // ============================================================
    // 动作
    // ============================================================

    /** 强制停止 */
    fun forceStop(pkg: String): Boolean {
        val r = run("am force-stop $pkg") ?: return false
        return !r.contains("Error", ignoreCase = true)
    }

    /** 冻结：统一走 FreezeAbility（有设备所有者就自动用 DPM 隐藏） */
    fun freeze(context: Context, pkg: String): Boolean =
        mio.lock.kill.core.protect.FreezeAbility.freeze(context, pkg)

    /** 解冻 */
    fun unfreeze(context: Context, pkg: String): Boolean =
        mio.lock.kill.core.protect.FreezeAbility.unfreeze(context, pkg)

    /**
     * 强力卸载：先停用绕过设备管理器，再卸载。
     */
    fun forceUninstall(context: Context, pkg: String): Boolean {
        AppLogger.i(TAG, "forceUninstall: $pkg")
        if (!hasShell()) {
            AppLogger.w(TAG, "无 Shell 通道，无法强力卸载")
            return false
        }
        forceStop(pkg)
        run("pm disable-user --user 0 $pkg")
        val r = run("pm uninstall --user 0 $pkg")
        val ok = r?.contains("Success", ignoreCase = true) == true
        AppLogger.i(TAG, "forceUninstall 结果: ok=$ok")
        return ok
    }

    /**
     * 按规则动作执行处置。
     *
     * @param action kill / freeze / warn
     * @return 是否实际执行了处置
     */
    fun apply(context: Context, pkg: String, action: String): Boolean {
        return when (action) {
            ACTION_KILL -> forceUninstall(context, pkg)
            ACTION_FREEZE -> freeze(context, pkg)
            else -> false
        }
    }

    /** 综合处置：停止 + 冻结，用于确认级病毒但用户不想卸载时 */
    fun quarantine(context: Context, pkg: String): Boolean {
        val stopped = forceStop(pkg)
        val frozen = freeze(context, pkg)
        AppLogger.i(TAG, "quarantine $pkg: stop=$stopped freeze=$frozen")
        return frozen
    }

    /** 卸载状态 */
    enum class UninstallStatus {
        SUCCESS,
        /** 无提权通道，需要引导用户走系统卸载器 */
        NEED_SYSTEM_UI,
        /** 有通道但执行失败 */
        FAILED
    }

    /**
     * 卸载结果。
     *
     * [message] 携带真实原因，失败时直接展示给用户。
     */
    data class UninstallOutcome(
        val status: UninstallStatus,
        val message: String = ""
    )
    /**
     * 带结果反馈的卸载。
     *
     * 流程：停止 → 停用（绕过设备管理器）→ 卸载。
     * 每一步都校验包是否还在，避免 pm 返回值不可靠。
     */
    /**
     * 带结果反馈的强力卸载。
     *
     * 流程：停止 → 冻结 → 卸载。
     * 冻结后 pm uninstall 即可绕过设备管理器。
     *
     * 返回的 [UninstallOutcome.message] 携带每一步的真实输出，
     * 失败时直接展示给用户，不使用占位文字。
     */
    fun uninstallChecked(context: Context, pkg: String): UninstallOutcome {
        AppLogger.i(TAG, "uninstallChecked: $pkg")

        if (!hasShell()) {
            AppLogger.w(TAG, "无 Shell 通道")
            return UninstallOutcome(
                UninstallStatus.NEED_SYSTEM_UI,
                "当前没有 Shizuku 或 Root 权限，无法直接卸载"
            )
        }

        val log = StringBuilder()

        val stopOut = run("am force-stop $pkg")
        log.append("stop: ").append(stopOut ?: "无输出").append("\n")

        val freezeOut = run("pm disable-user --user 0 $pkg")
        log.append("freeze: ").append(freezeOut?.trim() ?: "无输出").append("\n")

        val uninstallOut = run("pm uninstall --user 0 $pkg")
        log.append("uninstall: ").append(uninstallOut?.trim() ?: "无输出")

        // Shell 复核：包已不存在即成功
        if (!existsByShell(pkg)) {
            AppLogger.i(TAG, "卸载成功")
            return UninstallOutcome(UninstallStatus.SUCCESS)
        }

        // 失败：判断是否设备所有者
        if (isDeviceOwnerApp(pkg)) {
            return UninstallOutcome(
                UninstallStatus.FAILED,
                "该应用是设备所有者，系统不允许卸载。\n\n" + log
            )
        }

        AppLogger.w(TAG, "卸载失败: " + log)
        return UninstallOutcome(UninstallStatus.FAILED, log.toString())
    }

    /** 是否为设备所有者应用（这种真的删不掉） */
    private fun isDeviceOwnerApp(pkg: String): Boolean {
        val dump = run("dumpsys device_policy") ?: return false
        return dump.contains("Device Owner") &&
            dump.contains(pkg) &&
            !dump.contains("Device Owner Type: -1")
    }

    /**
     * 用 Shell 判断包是否存在。
     *
     * 不走 PackageManager，避免缓存导致误判。
     */
    fun existsByShell(pkg: String): Boolean {
        val out = run("pm list packages $pkg") ?: return isInstalledFallback(pkg)
        return out.contains("package:$pkg")
    }

    /** Shell 不可用时的兜底判断 */
    private fun isInstalledFallback(pkg: String): Boolean = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("pm", "list", "packages", pkg))
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        out.contains("package:$pkg")
    }.getOrDefault(true)

    /** 包是否仍安装 */
    fun isInstalled(context: Context, pkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    }.getOrDefault(false)

    /** 拉起系统卸载器 */
    fun openSystemUninstaller(context: Context, pkg: String) {
        runCatching {
            val intent = android.content.Intent(
                android.content.Intent.ACTION_DELETE,
                android.net.Uri.parse("package:" + pkg)
            ).apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
        }.onFailure { AppLogger.e(TAG, "打开系统卸载器失败: " + it.message) }
    }
}
