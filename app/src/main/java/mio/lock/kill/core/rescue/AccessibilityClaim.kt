package mio.lock.kill.core.rescue

import android.content.Context
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 无障碍抢占。
 *
 * 思路：通过 ADB/Root 反复把「只含自己」的无障碍列表写回系统。
 * 其他应用的无障碍服务被移出后立即失效，它们的悬浮层随之消失，
 * 而本应用的无障碍始终在位。
 *
 * 注意：写入必须使用 `包名/.类名` 短格式，全名格式会被系统自动回填。
 */
object AccessibilityClaim {

    private const val TAG = "A11yClaim"

    /** 本应用的无障碍组件（短格式） */
    private fun selfService(context: Context): String {
        val pkg = context.packageName
        return "$pkg/.MyAccessibilityService"
    }

    /**
     * 只保留本应用的无障碍。
     *
     * @return 是否写入成功
     */
    fun claimExclusive(context: Context): Boolean {
        val self = selfService(context)
        val cmd = "settings put secure enabled_accessibility_services " + self +
            " && settings put secure accessibility_enabled 1"

        val out = ShizukuCommandRunner.execute(cmd)
            ?: ShizukuCommandRunner.executeAsRoot(cmd)

        AppLogger.i(TAG, "claimExclusive -> " + (out ?: "null"))
        return verify(context)
    }

    /** 当前列表是否只剩自己 */
    fun verify(context: Context): Boolean {
        val cur = readCurrent()
        val self = selfService(context)
        AppLogger.d(TAG, "verify: cur=$cur self=$self")
        return cur != null && cur.trim() == self
    }

    /** 读取当前无障碍列表 */
    fun readCurrent(): String? {
        return ShizukuCommandRunner.execute(
            "settings get secure enabled_accessibility_services"
        ) ?: ShizukuCommandRunner.executeAsRoot(
            "settings get secure enabled_accessibility_services"
        )
    }

    /** 恢复为指定列表 */
    fun restore(list: String): Boolean {
        val cmd = "settings put secure enabled_accessibility_services " + list +
            " && settings put secure accessibility_enabled 1"
        val out = ShizukuCommandRunner.execute(cmd)
            ?: ShizukuCommandRunner.executeAsRoot(cmd)
        return out != null
    }
}
