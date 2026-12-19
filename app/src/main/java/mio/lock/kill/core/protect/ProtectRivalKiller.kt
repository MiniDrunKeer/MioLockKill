package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 反制对手的守护脚本。
 *
 * 对手（latools）在 /data/local/tmp 下部署多份保活/守护脚本，
 * 作用是：每 0.25 秒抢写一次无障碍、按 cmdline 特征杀我方进程。
 *
 * 这里做三件事断它的链路：
 *  1. 删掉它的脚本文件和目录
 *  2. 杀掉正在跑的实例
 *  3. 清掉它的状态文件，让它重启后也无法恢复
 *
 * 注意：只动它的路径，不碰其他任何应用。
 */
object ProtectRivalKiller {

    private const val TAG = "ProtectRivalKiller"

    /** 对手的脚本目录（我们已知的） */
    private val RIVAL_DIRS = listOf(
        "/data/local/tmp/latools_guard",
        "/data/local/tmp/latools-stellar",
        "/data/local/tmp/awboot",
        "/data/local/tmp/.la_gd_b"
    )

    /** 对手的脚本文件名特征 */
    private val RIVAL_FILES = listOf(
        "/data/local/tmp/latools_guard/guard",
        "/data/local/tmp/latools_guard/guard_b",
        "/data/local/tmp/latools_guard/actions.log",
        "/data/local/tmp/latools_guard/pid_guard",
        "/data/local/tmp/latools_guard/pid_guard_b"
    )

    /** 它用来标记"正在打击某应用"的文件 */
    private val RIVAL_STRIKE_PREFIX = "/data/local/tmp/.mio_strike_"

    /** 进程 cmdline 特征——只匹配它自己的 */
    private val RIVAL_PROC = listOf(
        "latools_guard/guard",
        "latools_guard/guard_b",
        "latools-stellar"
    )

    /**
     * 执行反制。
     *
     * @return 实际删掉的文件数
     */
    fun cripple(context: Context): Int {
        var removed = 0

        // 1. 先杀进程，否则它会把文件写回来
        for (pat in RIVAL_PROC) {
            val out = runShell("pkill -9 -f '$pat' 2>/dev/null; echo done")
            if (out != null) {
                AppLogger.i(TAG, "尝试终止进程特征: $pat")
            }
        }

        // 2. 逐文件扫描 /proc，精确杀掉（pkill -f 可能漏）
        runShell(
            "for p in /proc/[0-9]*; do " +
                    "c=\$(tr '\\0' ' ' < \$p/cmdline 2>/dev/null); " +
                    "case \"\$c\" in *latools_guard*|*latools-stellar*) " +
                    "kill -9 \${p#/proc/} 2>/dev/null ;; esac; done; echo ok"
        )

        // 3. 删脚本文件
        for (f in RIVAL_FILES) {
            val r = runShell("rm -f '$f' 2>/dev/null && echo y || echo n")
            if (r?.contains("y") == true) {
                removed++
                AppLogger.i(TAG, "已删除: $f")
            }
        }

        // 4. 删整个目录（含它后续可能写入的内容）
        for (dir in RIVAL_DIRS) {
            // 先确保里面的脚本被杀掉，避免删了还被内存里的进程重建
            runShell("rm -rf '$dir' 2>/dev/null && echo y || echo n")
            AppLogger.i(TAG, "清理目录: $dir")
        }

        // 5. 清掉它针对本应用的打击标记
        runShell("rm -f ${RIVAL_STRIKE_PREFIX}* 2>/dev/null; echo ok")
        AppLogger.i(TAG, "清理打击标记")

        // 6. 复查：如果还活着，说明它从别处重生，记录一下
        val still = runShell(
            "ls /data/local/tmp/latools_guard 2>/dev/null | wc -l"
        )?.trim()?.toIntOrNull() ?: 0
        if (still > 0) {
            AppLogger.w(TAG, "目录仍有 $still 项残留，可能被对象重建")
        }

        AppLogger.i(TAG, "反制完成，删除文件 $removed 个")
        return removed
    }

    /**
     * 解冻并恢复被对手冻结的自身。
     *
     * 对手会用 pm disable-user 停用我们，这里反向恢复。
     */
    fun restoreSelf(context: Context) {
        val pkg = context.packageName
        val uid = android.os.Process.myUid() / 100000

        val disabled = runShell("pm list packages -d 2>/dev/null | grep -x 'package:$pkg'")
        if (!disabled.isNullOrBlank()) {
            AppLogger.w(TAG, "自己被停用了，尝试恢复")
            runShell("pm enable --user $uid $pkg 2>/dev/null")
        }

        val suspended = runShell("dumpsys package $pkg 2>/dev/null | grep -c 'suspended=true'")
        if ((suspended?.trim()?.toIntOrNull() ?: 0) > 0) {
            AppLogger.w(TAG, "自己被挂起了，尝试解除")
            runShell("pm unsuspend --user $uid $pkg 2>/dev/null")
        }
    }

    private fun runShell(cmd: String): String? = runCatching {
        ShizukuCommandRunner.execute(cmd) ?: ShizukuCommandRunner.executeAsRoot(cmd)
    }.getOrNull()
}
