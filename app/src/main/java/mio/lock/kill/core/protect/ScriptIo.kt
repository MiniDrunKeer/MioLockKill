package mio.lock.kill.core.protect

import mio.lock.kill.MyApplication
import mio.lock.kill.core.shell.ShellRunner
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.io.File

/**
 * 脚本部署与启动。
 *
 * 性能要点（踩过的坑）：
 *  每次 su -c 约 70ms，一次脚本写入若逐段调用会产生 150+ 次 su，
 *  单个脚本就要 10 秒，四个脚本叠加直接把主线程卡死。
 *
 *  所以这里：
 *   1. root 状态只探测一次并缓存
 *   2. 写入合并成「一次 su 执行完整命令」，不再逐段往返
 *   3. 用单引号 heredoc 写入，避免 base64 分段
 */
internal object ScriptIo {

    private const val TAG = "ScriptIo"

    /** root 探测结果缓存：null=未探测 */
    @Volatile
    private var rootCached: Boolean? = null

    fun hasRoot(): Boolean {
        rootCached?.let { return it }
        val r = runCatching { ShizukuCommandRunner.isRootAvailable() }.getOrDefault(false)
        rootCached = r
        AppLogger.i(TAG, "root 探测: $r")
        return r
    }

    /** 清掉缓存（授权变化时调用） */
    fun resetRootCache() {
        rootCached = null
    }

    /** 有 root 走 root，否则回落 shell（原实现） */
    fun exec(cmd: String): String? {
        if (hasRoot()) {
            val r = runCatching<String?> { ShizukuCommandRunner.executeAsRoot(cmd) }.getOrNull()
            if (r != null) return r
        }
        return runCatching<String?> { ShizukuCommandRunner.execute(cmd) }.getOrNull()
    }

    /** 兼容旧调用名 */
    fun execPrivileged(cmd: String): String? = exec(cmd)

    /**
     * 写脚本文件。
     *
     * 关键优化：内容先 base64，再一次 su 里完成
     * 「写临时 b64 文件 → 解码 → chmod → 校验」，
     * 而不是每 700 字节调用一次 shell。
     */
    fun write(path: String, content: String, mode: String = "755"): Boolean {
        val bytes = content.toByteArray(Charsets.UTF_8)
        val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)

        val dir = path.substringBeforeLast('/')
        val tmpB64 = "$dir/.w"

        // 一次 shell 完成全部：清空 → 分段追加 b64 → 解码 → chmod
        val sb = StringBuilder()
        sb.append("mkdir -p ").append(q(dir)).append("; ")
        sb.append("rm -f ").append(q(path)).append(" ").append(q(tmpB64)).append("; ")
        sb.append(": > ").append(q(tmpB64)).append("; ")

        // 分段追加，但仍是在同一个 shell 里执行（一次 su）
        val chunk = 900
        var offset = 0
        while (offset < b64.length) {
            val end = minOf(offset + chunk, b64.length)
            sb.append("printf %s '").append(b64, offset, end).append("' >> ")
                .append(q(tmpB64)).append("; ")
            offset = end
        }

        sb.append("base64 -d ").append(q(tmpB64)).append(" > ").append(q(path)).append("; ")
        sb.append("rm -f ").append(q(tmpB64)).append("; ")
        sb.append("chmod ").append(mode).append(" ").append(q(path)).append("; ")
        sb.append("wc -c < ").append(q(path))

        val out = exec(sb.toString())
        val size = out?.trim()?.lines()?.lastOrNull()?.trim()?.toIntOrNull() ?: -1
        val ok = size == bytes.size
        if (!ok) AppLogger.e(TAG, "write $path 实际=$size 期望=${bytes.size}")
        return ok
    }

    fun ensureDir(path: String) {
        exec("mkdir -p ${q(path)} && chmod 771 ${q(path)}")
    }

    fun touch(path: String) {
        exec("mkdir -p ${q(path.substringBeforeLast('/'))}; touch ${q(path)}; chmod 666 ${q(path)}")
    }

    fun remove(path: String) {
        exec("rm -f ${q(path)}")
    }

    fun aliveByLock(lockPath: String): Boolean {
        val out = exec("cat ${q(lockPath)} 2>/dev/null")?.trim().orEmpty()
        val pid = out.lineSequence().firstOrNull()?.trim()?.toIntOrNull() ?: return false
        if (pid <= 0) return false
        val r = exec("kill -0 $pid 2>/dev/null && echo yes")
        return r?.contains("yes") == true
    }

    fun aliveByPidFile(pidPath: String): Boolean = aliveByLock(pidPath)

    fun killByPath(scriptPath: String) {
        exec("pkill -9 -f ${q(scriptPath)} 2>/dev/null")
    }

    fun killPid(pid: Int) {
        if (pid > 0) exec("kill -9 $pid 2>/dev/null")
    }

    /**
     * 后台拉起脚本。有 root 时 uid=0，同 UID 的对手 kill 不动。
     */
    fun launchDetached(scriptPath: String) {
        val cmd = if (hasRoot()) {
            "setsid /system/bin/sh " + q(scriptPath) + " < /dev/null > /dev/null 2>&1 &"
        } else {
            "( setsid /system/bin/sh " + q(scriptPath) + " < /dev/null > /dev/null 2>&1 & ) &"
        }
        exec(cmd)
        AppLogger.i(TAG, "启动 " + (if (hasRoot()) "root" else "shell") + ": " + scriptPath)
    }

    fun readFile(path: String, maxLines: Int = 200): String =
        exec("tail -n $maxLines ${q(path)} 2>/dev/null") ?: ""

    fun localFile(path: String): File = File(path)

    /** 绝对路径不需要引号，统一加避免空格问题 */
    private fun q(s: String): String = "'" + s.replace("'", "'\\''") + "'"
}
