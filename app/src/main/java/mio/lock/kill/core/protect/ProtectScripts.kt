package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 保活脚本管理。
 *
 * 把本 App 散落在各处的守护脚本统一登记、统一查询、统一启停。
 *
 * 为什么要集中管理：
 *  脚本分布在 /data/local/tmp、/data/local/tmp/mio_lock_kill、App 私有目录三处，
 *  而且互相有拉起关系（watchdog 拉 guard），
 *  逐个 kill 往往会立刻被拉回来，必须按"先断上层、再断目标"的顺序停。
 */
object ProtectScripts {

    private const val TAG = "ProtectScripts"

    /** 脚本角色 */
    enum class Role(val label: String) {
        WATCHDOG("看门狗"),
        GUARD("无障碍压制"),
        RESCUE("救援监听"),
        QUARANTINE("隔离区压制"),
        LEGACY("旧版残留")
    }

    /** 一条脚本记录 */
    data class ScriptInfo(
        val role: Role,
        val name: String,
        val path: String,
        /** 关联的 flag 文件，删除它脚本才会自然退出 */
        val flagPath: String?,
        val running: Boolean,
        val pids: List<Int>,
        /** 是否有上层会把它拉起来 */
        val revivedBy: String?
    ) {
        val displayName: String get() = "${role.label} · $name"
    }

    // ============================================================
    // 登记表
    // ============================================================

    /** 当前版本的脚本 */
    private fun currentScripts(): List<Triple<Role, String, Pair<String, String?>>> = listOf(
        Triple(Role.WATCHDOG, "watchdog.sh", ProtectPaths.root + "/watchdog.sh" to ProtectPaths.root + "/watch.flag"),
        Triple(Role.GUARD, "guard.sh", ProtectGuard.script to ProtectGuard.flag),
        Triple(Role.RESCUE, "rescue.sh", ProtectRescue.script to ProtectRescue.flag),
        Triple(Role.QUARANTINE, "quarantine.sh", ProtectQuarantine.script to ProtectQuarantine.flag)
    )

    /** 历史遗留脚本，统一归到 LEGACY */
    private val legacyScripts = listOf(
        "/data/local/tmp/.mio_guard.sh" to "/data/local/tmp/.mio_guard.flag",
        "/data/local/tmp/mio_ka/daemon.sh" to "/data/local/tmp/mio_ka/daemon.flag",
        "/data/user/0/mio.lock.kill/files/keep_alive_auto.sh" to null,
        "/data/user/0/mio.lock.kill/files/keep_alive_flags.sh" to null,
        "/data/local/tmp/mio_lock_kill/rescue_daemon.sh" to null
    )

    // ============================================================
    // 查询
    // ============================================================

    /** 列出全部脚本及其运行状态 */
    fun scan(context: Context): List<ScriptInfo> {
        val out = mutableListOf<ScriptInfo>()

        for ((role, name, paths) in currentScripts()) {
            val (path, flag) = paths
            val pids = pidsOf(path)
            out.add(
                ScriptInfo(
                    role = role,
                    name = name,
                    path = path,
                    flagPath = flag,
                    running = pids.isNotEmpty(),
                    pids = pids,
                    revivedBy = if (role != Role.WATCHDOG && isWatchdogAlive()) "watchdog.sh" else null
                )
            )
        }

        for ((path, flag) in legacyScripts) {
            val pids = pidsOf(path)
            if (pids.isEmpty()) continue
            out.add(
                ScriptInfo(
                    role = Role.LEGACY,
                    name = path.substringAfterLast('/'),
                    path = path,
                    flagPath = flag,
                    running = true,
                    pids = pids,
                    revivedBy = null
                )
            )
        }

        return out
    }

    private fun isWatchdogAlive(): Boolean = pidsOf(ProtectPaths.root + "/watchdog.sh").isNotEmpty()

    /**
     * 按脚本路径找 PID。
     *
     * 注意两个坑：
     *  1. pgrep -f 会把"正在执行 pgrep 的那个 shell"也匹配进去，
     *     因为它自己的命令行里就带着这个路径
     *  2. busybox 的 pgrep 不支持 \Q..\E 转义
     *
     * 所以用 ps 拿到完整命令行，逐行精确比对，并排除本次调用自身的 PID。
     */
    private fun pidsOf(scriptPath: String): List<Int> {
        val raw = ScriptIo.exec("ps -A -o PID,ARGS 2>/dev/null") ?: return emptyList()
        val myPid = ScriptIo.exec("echo \$\$ 2>/dev/null")?.trim()?.toIntOrNull()

        return raw.lineSequence()
            .mapNotNull { line ->
                val t = line.trim()
                val sp = t.indexOf(' ')
                if (sp <= 0) return@mapNotNull null
                val pid = t.substring(0, sp).toIntOrNull() ?: return@mapNotNull null
                val args = t.substring(sp + 1)
                // 必须是脚本进程本身：命令行以 sh/busybox sh/mksh 开头
                val shellLike = args.startsWith("sh ") || args.startsWith("/system/bin/sh ") || args.startsWith("/data/adb/ksu/bin/busybox sh ")
                if (!shellLike) return@mapNotNull null
                if (!args.contains(scriptPath)) return@mapNotNull null
                // 排除自己（以及 ps 那条命令本身）
                if (myPid != null && pid == myPid) return@mapNotNull null
                if (args.contains("ps -A -o PID,ARGS")) return@mapNotNull null
                pid
            }
            .distinct()
            .toList()
    }

    // ============================================================
    // 停止
    // ============================================================

    /**
     * 停止单个脚本。
     *
     * 顺序很重要：
     *  1. 先删 flag（否则脚本自己会继续循环）
     *  2. 停掉可能拉起它的上层（watchdog）
     *  3. 再 kill
     */
    fun stop(context: Context, info: ScriptInfo, alsoStopWatchdog: Boolean = true): Boolean {
        AppLogger.i(TAG, "stop ${info.displayName}")

        if (alsoStopWatchdog && info.role != Role.WATCHDOG && isWatchdogAlive()) {
            stopWatchdog()
        }

        info.flagPath?.let { ScriptIo.remove(it) }

        // 先温和终止，再强杀
        for (pid in info.pids) {
            ScriptIo.exec("kill $pid 2>/dev/null")
        }
        Thread.sleep(200)

        val left = pidsOf(info.path)
        for (pid in left) {
            ScriptIo.exec("kill -9 $pid 2>/dev/null")
        }
        Thread.sleep(200)

        val ok = pidsOf(info.path).isEmpty()
        AppLogger.i(TAG, "stop ${info.name} -> ok=$ok")
        return ok
    }

    /** 专门停看门狗：先删 flag 再杀，避免它 15 秒后回来 */
    fun stopWatchdog(): Boolean {
        val path = ProtectPaths.root + "/watchdog.sh"
        ScriptIo.remove(ProtectPaths.root + "/watch.flag")
        for (pid in pidsOf(path)) ScriptIo.exec("kill -9 $pid 2>/dev/null")
        Thread.sleep(300)
        val ok = pidsOf(path).isEmpty()
        AppLogger.i(TAG, "stopWatchdog -> ok=$ok")
        return ok
    }

    /**
     * 全部停止。
     *
     * 先看门狗，再各脚本，最后清残留。
     */
    fun stopAll(context: Context): Int {
        AppLogger.i(TAG, "========== stopAll ==========")
        var stopped = 0

        // 1. 上层先断
        stopWatchdog()

        // 2. 逐个停
        for (info in scan(context)) {
            if (info.running && stop(context, info, alsoStopWatchdog = false)) stopped++
        }

        // 3. 兜底清理遗留
        for ((path, flag) in legacyScripts) {
            flag?.let { ScriptIo.remove(it) }
            for (pid in pidsOf(path)) {
                ScriptIo.exec("kill -9 $pid 2>/dev/null")
                stopped++
            }
        }

        // 4. 清掉所有 flag，防止进程被系统重启后自己又跑起来
        ScriptIo.remove(ProtectPaths.root + "/watch.flag")
        ScriptIo.remove(ProtectGuard.flag)
        ScriptIo.remove(ProtectRescue.flag)
        ScriptIo.remove(ProtectQuarantine.flag)

        AppLogger.i(TAG, "stopAll 结束, 停止 $stopped 个")
        return stopped
    }

    // ============================================================
    // 日志
    // ============================================================

    /** 读某个脚本的日志（取同目录下的 .log） */
    fun readLog(info: ScriptInfo, maxLines: Int = 60): String {
        val logPath = when (info.role) {
            Role.GUARD -> ProtectGuard.log
            Role.RESCUE -> ProtectRescue.log
            Role.QUARANTINE -> ProtectQuarantine.log
            Role.WATCHDOG -> ProtectPaths.root + "/watchdog.log"
            Role.LEGACY -> info.path.substringBeforeLast(".sh") + ".log"
        }
        return ScriptIo.readFile(logPath, maxLines)
    }
}
