package mio.lock.kill.core.protect

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.MyApplication
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 冻结通道。
 *
 * 优先级（统一在这里判定，其它模块不要再各写一套）：
 *  1. 设备所有者 → setApplicationHidden（第三方 pm enable 解不开，最硬）
 *  2. 没有所有者 → pm disable-user + 隔离区脚本持续压制
 */
object FreezeAbility {

    private const val TAG = "FreezeAbility"

    private const val ADMIN_CLASS = "mio.lock.kill.admin.DaReceiver"

    fun adminComponent(context: Context): ComponentName =
        ComponentName(context.packageName, ADMIN_CLASS)

    fun dpm(context: Context): DevicePolicyManager? =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager

    fun isDeviceOwner(context: Context): Boolean = runCatching {
        dpm(context)?.isDeviceOwnerApp(context.packageName) == true
    }.getOrDefault(false)

    /** stub DevicePolicyManager 未暴露 isAdminActive, 走反射 */
    fun isAdminActive(context: Context): Boolean = runCatching {
        val d = dpm(context) ?: return@runCatching false
        val m = d.javaClass.getMethod("isAdminActive", ComponentName::class.java)
        m.invoke(d, adminComponent(context)) == true
    }.getOrDefault(false)

    /**
     * 是否有可用的特权通道。
     *
     * 三条都要查，缺一不可：
     *   1. stellar_server 进程活着（libstellar.so 拉起的独立服务）
     *      这是现在的主力通道 —— 它不依赖 App 进程，被杀也能自愈
     *   2. App 内 Binder 已连接（旧路径，兼容）
     *   3. root 可用（最后兜底）
     *
     * 之前只查 2 和 3，导致 so 服务明明在跑、
     * 界面却报「无 Shell 通道」，手动救援点不动。
     */
    fun hasShell(): Boolean =
        ShizukuCommandRunner.checkAvailable() || ShizukuCommandRunner.isRootAvailable()

    // ============================================================
    // 冻结
    // ============================================================

    fun freeze(context: Context, pkg: String): Boolean {
        if (pkg.isBlank() || pkg == context.packageName) return false

        if (isDeviceOwner(context)) {
            val ok = runCatching { hideForOwner(context, pkg, true) }.getOrDefault(false)
            if (ok) {
                AppLogger.i(TAG, "freeze[owner] $pkg")
                return true
            }
            AppLogger.w(TAG, "owner 冻结失败，回落 shell: $pkg")
        }

        shell("pm disable-user --user 0 $pkg")
        val ok = isFrozen(pkg)
        AppLogger.i(TAG, "freeze[shell] $pkg ok=$ok")
        return ok
    }

    /**
     * 解冻。
     *
     * 成功判据只有一个：解完之后确认它真的处于启用状态。
     * 不要用 shell 输出判断，pm 的返回值不可靠。
     */
    fun unfreeze(context: Context, pkg: String): Boolean {
        if (pkg.isBlank()) return false

        // 设备所有者隐藏过的，先取消隐藏
        if (isDeviceOwner(context)) {
            runCatching { hideForOwner(context, pkg, false) }
        }

        shell("pm enable --user 0 $pkg")
        shell("pm unsuspend --user 0 $pkg")
        shell("pm unhide $pkg")

        val st = enabledState(pkg)
        val ok = st == false   // false = 已启用
        AppLogger.i(TAG, "unfreeze $pkg enabledState=$st ok=$ok")
        return ok
    }

    /**
     * 读取应用的启用状态。
     *
     * @return true = 已禁用(冻结) / false = 正常启用 / null = 查询失败
     *
     * 只认 "User 0:" 那一行里的 enabled 字段，
     * 避免匹配到卸载状态里的其它 enabled=。
     */
    fun enabledState(pkg: String): Boolean? {
        val out = shell("dumpsys package $pkg") ?: return null
        if (!out.contains("Package [$pkg]")) return null

        // 优先取 User 0 段
        val userLine = out.lineSequence().firstOrNull {
            it.trim().startsWith("User 0:") && it.contains("enabled=")
        }
        val target = userLine
            ?: out.lineSequence().firstOrNull {
                it.contains("enabled=") && !it.contains("FirstInstallTime")
            }
            ?: return null

        val v = Regex("enabled=(\\w+)").find(target)?.groupValues?.get(1) ?: return null
        return when (v) {
            "false", "2", "3" -> true      // 已禁用
            "true", "0", "default" -> false // 启用
            else -> null
        }
    }

    fun isFrozen(pkg: String): Boolean = enabledState(pkg) == true

    fun isEnabled(pkg: String): Boolean = enabledState(pkg) == false

    fun forceStop(pkg: String): Boolean {
        shell("am force-stop $pkg")
        return true
    }

    fun isInstalled(pkg: String): Boolean {
        val out = shell("pm list packages $pkg") ?: return false
        return out.lineSequence().any { it.trim() == "package:$pkg" }
    }

    fun isSystemApp(context: Context, pkg: String): Boolean = runCatching {
        val ai = context.packageManager.getApplicationInfo(pkg, 0)
        (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
            (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    }.getOrDefault(true)

    /** 统一 Shell 通道：Stellar 优先，回落 Root */
    fun shell(cmd: String): String? =
        ShizukuCommandRunner.execute(cmd) ?: ShizukuCommandRunner.executeAsRoot(cmd)

    /**
     * 反射调用 setApplicationHidden。
     * 项目自带 DevicePolicyManager stub 没有这个方法，只能反射。
     */
    fun hideForOwner(context: Context, pkg: String, hidden: Boolean): Boolean = runCatching {
        val d = dpm(context) ?: return@runCatching false
        val m = d.javaClass.getMethod(
            "setApplicationHidden",
            ComponentName::class.java,
            String::class.java,
            Boolean::class.javaPrimitiveType
        )
        m.invoke(d, adminComponent(context), pkg, hidden) == true
    }.getOrDefault(false)
}
