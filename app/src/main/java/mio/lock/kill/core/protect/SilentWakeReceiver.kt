package mio.lock.kill.core.protect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 静默解冻接收器 —— 全程不碰任何 Activity。
 *
 * 为什么需要它：
 *
 *   进程被 cgroup freezer 冻住后，唯一能把它解冻的是系统服务端
 *   （AMS 在收到目标为该进程的组件启动请求时会 unwind）。
 *   但用 `am start -n pkg/.MainActivity` 解冻的代价是：
 *   一个 Activity 被真正创建，哪怕主题全透明，
 *   窗口仍然要 attach、要参与转场，用户能看到「拉回来了」的一帧。
 *
 *   而广播接收器属于【无界面组件】：
 *   系统只要把进程解冻、投递 onReceive 就行，
 *   整个过程不产生任何 Window，用户视角百分之百零变化。
 *
 * 使用方式（脚本里）：
 *
 *   am broadcast -a mio.lock.kill.SILENT_WAKE -p mio.lock.kill
 *
 * 收到后做两件事：
 *   1. 立刻解冻自身可能残留的 cgroup 冻结点（见 thawSelf）
 *   2. 拉起无障碍/保活服务，确保后续浮层能弹
 */
class SilentWakeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        val app = context.applicationContext
        AppLogger.i(TAG, "收到静默解冻请求: " + intent?.action)

        // onReceive 只有 10 秒预算，重活全部丢到后台线程
        Thread {
            runCatching {
                // 1. 解冻自己：某些 ROM 的解冻不彻底，这里补一刀
                thawSelf()

                // 2. 拉起后台服务（不碰 Activity）
                val pkg = app.packageName
                ScriptIo.exec(
                    "am start-foreground-service -n $pkg/mio.lock.kill.KeepAliveService"
                )
                ScriptIo.exec("am start-service -n $pkg/mio.lock.kill.ShellService")

                AppLogger.i(TAG, "静默解冻完成，后台服务已拉起")
            }.onFailure {
                AppLogger.e(TAG, "静默解冻失败: " + it.message)
            }
        }.apply { name = "silent-wake"; isDaemon = true }.start()
    }


    /**
     * 解冻自己。
     *
     * 为什么用 uid 目录而不是 apps/mio.lock.kill：
     *   Android 12+ 的 cgroup v2 层级是 apps/uid_<uid>/pid_<pid>，
     *   写错路径会静默失败，所以这里直接用 /proc/self/cgroup 里
     *   真实的那条路径，不猜。
     */
    private fun thawSelf() {
        runCatching {
            val selfCgroup = java.io.File("/proc/self/cgroup")
                .readLines()
                .firstOrNull { it.contains("apps/uid_") }
                ?: return
            // 0::/apps/uid_10523/pid_16284  → 取冒号后的路径
            val path = selfCgroup.substringAfter(0x3A.toChar()).trim()
            if (path.isEmpty() || !path.contains("pid_")) return
            val freezeFile = "/sys/fs/cgroup" + path + "/cgroup.freeze"
            ScriptIo.exec("echo 0 > " + freezeFile)
            AppLogger.i(TAG, "解冻写入: " + freezeFile)
        }
    }

    companion object {
        private const val TAG = "SilentWake"

        const val ACTION = "mio.lock.kill.SILENT_WAKE"
    }
}
