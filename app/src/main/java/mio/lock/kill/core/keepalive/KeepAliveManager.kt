package mio.lock.kill.core.keepalive

import android.content.Context
import android.util.Base64
import mio.lock.kill.core.shell.ShizukuHelper
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/**
 * 保活管理器 v2。
 *
 * 相比旧实现：
 *  - 不监听输入事件（旧版 getevent 是耗电主因）
 *  - 空闲 5 秒轮询一次
 *  - PID 落到单独文件，停用时按 PID 精确清理
 *  - 停用流程：删 flag -> 杀 PID -> 按脚本路径兜底杀
 */
object KeepAliveManager {

    private const val TAG = "KeepAlive"
    private const val INTERVAL = 5

    private fun dir(context: Context) = File("/data/local/tmp/mio_ka")
    private fun flagFile(context: Context) = File(dir(context), "enabled.flag")
    private fun scriptFile(context: Context) = File(dir(context), "daemon.sh")
    private fun pidFile(context: Context) = File(dir(context), "daemon.pid")
    private fun logFile(context: Context) = File(dir(context), "daemon.log")


    // ============================================================
    // 兼容层
    //
    // 旧版按 Scope（普通/自动）分别保活，现在合并成单一守护进程。
    // 这些方法保留签名，内部转调新的统一实现。
    // ============================================================

    /** 旧接口的保活作用域 */
    enum class Scope(val id: String) {
        AUTO_PROTECT("auto"),
        PROTECT("protect")
    }

    /** 守护脚本标识：用于 pgid / 锁文件名，按作用域区分 */
    fun scriptMark(scope: Scope): String = "keepalive_" + scope.id

    fun isEnabled(context: Context, scope: Scope): Boolean = isEnabled(context)

    fun enable(context: Context, scope: Scope): Boolean = enable(context)

    fun disable(context: Context, scope: Scope): Boolean = disable(context)

    /** 旧版用于同步配置，新实现无配置文件，直接忽略 */
    fun syncConfigToDaemon(context: Context, scope: Scope) {
        // 新实现不需要把配置同步到脚本，空实现即可
    }

    fun isEnabled(context: Context): Boolean {
        if (flagFile(context).exists()) return true
        return run("test -f " + flagFile(context).absolutePath + " && echo yes")
            ?.contains("yes") == true
    }

    fun enable(context: Context): Boolean {
        return runCatching {
            AppLogger.i(TAG, "enable")
            stopDaemon(context)

            val d = dir(context)
            run("mkdir -p " + d.absolutePath + " && chmod 771 " + d.absolutePath)

            writeRemote(context, scriptFile(context), buildScript(context), "755")
            writeRemote(context, flagFile(context), "1", "644")

            val out = run("nohup sh " + scriptFile(context).absolutePath + " >/dev/null 2>&1 &")
            AppLogger.i(TAG, "start: " + out)

            Thread.sleep(400)
            val pid = run("cat " + pidFile(context).absolutePath + " 2>/dev/null")
            AppLogger.i(TAG, "daemon pid: " + pid)
            true
        }.getOrElse {
            AppLogger.e(TAG, "enable 失败: " + it.message)
            false
        }
    }

    fun disable(context: Context): Boolean {
        return runCatching {
            AppLogger.i(TAG, "disable")
            run("rm -f " + flagFile(context).absolutePath)
            stopDaemon(context)

            Thread.sleep(400)
            val left = run("ps -A -o PID,CMD | grep mio_ka | grep -v grep | wc -l")
            AppLogger.i(TAG, "剩余进程数: " + (left?.trim() ?: "?"))
            true
        }.getOrElse {
            AppLogger.e(TAG, "disable 失败: " + it.message)
            false
        }
    }

    /** 按 PID 杀守护进程，逐级兜底 */
    private fun stopDaemon(context: Context) {
        val pidPath = pidFile(context).absolutePath
        val scriptPath = scriptFile(context).absolutePath

        // 先按 PID 精确杀
        run("kill -9 \$(cat " + pidPath + " 2>/dev/null) 2>/dev/null; rm -f " + pidPath)

        // 再按脚本路径兜底
        run("pkill -9 -f " + scriptPath)

        AppLogger.i(TAG, "stopDaemon done")
    }

    fun readLog(context: Context): String {
        return run("tail -n 60 " + logFile(context).absolutePath + " 2>/dev/null") ?: ""
    }

    private fun buildScript(context: Context): String {
        val raw = context.assets.open("keep_alive_v2.sh").bufferedReader().use { it.readText() }
        val selfPkg = context.packageName
        val service = selfPkg + "/mio.lock.kill.core.keepalive.KeepAliveForegroundService"
        return raw
            .replace("__DAEMON_DIR__", dir(context).absolutePath)
            .replace("__SCRIPT_MARK__", "mio_ka_daemon")
            .replace("__FLAG_FILE__", flagFile(context).absolutePath)
            .replace("__PID_FILE__", pidFile(context).absolutePath)
            .replace("__LOG_FILE__", logFile(context).absolutePath)
            .replace("__SELF_PKG__", selfPkg)
            .replace("__SERVICE__", service)
            .replace("__INTERVAL__", INTERVAL.toString())
    }

    private fun writeRemote(context: Context, file: File, content: String, mode: String) {
        val b64 = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        run("echo " + b64 + " | base64 -d > " + file.absolutePath +
            " && chmod " + mode + " " + file.absolutePath)
    }

    private fun run(cmd: String): String? {
        return try {
            if (isRootAvailable()) execRoot(cmd)
            else if (ShizukuHelper.isAvailable()) execShizuku(cmd)
            else { AppLogger.w(TAG, "无 Root / Shizuku"); null }
        } catch (e: Throwable) {
            AppLogger.e(TAG, "run 失败: " + e.message)
            null
        }
    }

    private fun isRootAvailable(): Boolean = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id -u"))
        val out = p.inputStream.bufferedReader().readText().trim()
        p.waitFor()
        out == "0"
    }.getOrDefault(false)

    private fun execRoot(command: String): String? = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
        val sb = StringBuilder()
        BufferedReader(InputStreamReader(p.inputStream)).use { r ->
            var line: String?
            while (r.readLine().also { line = it } != null) sb.append(line).append("\n")
        }
        p.waitFor()
        sb.toString().trim()
    }.getOrNull()

    private fun execShizuku(command: String): String? = runCatching {
        val b64 = Base64.encodeToString(command.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val wrapped = "sh -c \"\$(echo " + b64 + " | base64 -d)\""
        val cmdArr = arrayOf<String?>("sh", "-c", command)
        roro.stellar.Stellar.newProcess(cmdArr, null, null)?.let { proc ->
            val sb = StringBuilder()
            BufferedReader(InputStreamReader(proc.inputStream)).use { r ->
                var line: String?
                while (r.readLine().also { line = it } != null) sb.append(line).append("\n")
            }
            proc.waitFor()
            sb.toString().trim()
        }
    }.getOrNull()
}
