package mio.lock.kill.core.rescue

import android.content.Context
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 救援用的设备管理器。
 *
 * 优先通过 Shizuku/Root 执行 `dpm set-active-admin` 一键激活，
 * 无需用户手动确认；失败时回退到系统激活页。
 */
object RescueAdmin {

    private const val TAG = "RescueAdmin"

    /** 与 Manifest 中注册的组件一致 */
    private const val ADMIN_CLASS = "mio.lock.kill.admin.DaReceiver"

    /** 系统常量（stub 中缺失，直接写字面值） */
    private const val ACTION_ADD_DEVICE_ADMIN = "android.app.action.ADD_DEVICE_ADMIN"
    private const val EXTRA_DEVICE_ADMIN = "android.app.extra.DEVICE_ADMIN"
    private const val EXTRA_ADD_EXPLANATION = "android.app.extra.ADD_EXPLANATION"

    /**
     * 统一执行入口。
     *
     * 优先 libstellar.so 起的独立服务（shell 身份，不依赖 App 存活），
     * 拿不到才退回 root。
     */
    private fun runShell(context: Context, cmd: String): String? =
        ShizukuCommandRunner.execute(cmd)
            ?: ShizukuCommandRunner.executeAsRoot(cmd)

    fun componentName(context: Context): String =
        context.packageName + "/" + ADMIN_CLASS

    /**
     * 是否已激活为设备管理员。
     *
     * 踩过的坑：
     *   1. 没有 `dpm list-active-admins` 这个命令（只有 list-owners），
     *      旧代码拿它当主查询，必然失败。
     *   2. 回退用的 `grep -q` 成功时不输出任何内容，
     *      上层拿到的 out 是空串，contains() 自然 false —— 判断永远不成立。
     *
     * 现在直接查 dumpsys，并且让 shell 明确输出一个标记，
     * 不依赖 grep 的退出码。
     */
    fun isActive(context: Context): Boolean {
        val cls = ADMIN_CLASS
        val cmd = "if dumpsys device_policy 2>/dev/null | grep -q \"" + cls + "\"; " +
            "then echo ACTIVE; else echo INACTIVE; fi"
        val out = runShell(context, cmd).orEmpty()
        val ok = out.contains("ACTIVE")
        AppLogger.d(TAG, "isActive=$ok (raw=" + out.take(40) + ")")
        return ok
    }

    /**
     * 一键激活设备管理员。
     *
     * 通过 Shizuku/Root 直接调用 dpm，不需要用户点确认。
     *
     * @return 激活是否成功
     */
    fun activateViaShell(context: Context): Boolean {
        val comp = componentName(context)
        val cmd = "dpm set-active-admin " + comp
        AppLogger.i(TAG, "执行: " + cmd)

        val out = runShell(context, cmd)
        AppLogger.i(TAG, "结果: " + (out ?: "null"))
        val ok = out?.contains("Success", ignoreCase = true) == true || isActive(context)
        return ok
    }

    /** 回退方案：拉起系统激活页 */
    fun requestActivate(context: Context) {
        runCatching {
            val intent = android.content.Intent(ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(
                    EXTRA_DEVICE_ADMIN,
                    android.content.ComponentName(context, ADMIN_CLASS)
                )
                putExtra(
                    EXTRA_ADD_EXPLANATION,
                    "开启后可保证救援功能在应用被冻结时仍能响应"
                )
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { AppLogger.e(TAG, "拉起激活页失败: " + it.message) }
    }

    /** 撤销激活 */
    fun deactivate(context: Context) {
        val cmd = "dpm remove-active-admin " + componentName(context)
        ShizukuCommandRunner.execute(cmd)
            ?: ShizukuCommandRunner.executeAsRoot(cmd)
    }
}
