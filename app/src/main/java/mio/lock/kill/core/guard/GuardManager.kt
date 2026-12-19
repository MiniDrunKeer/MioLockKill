package mio.lock.kill.core.guard

import android.content.Context
import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.io.File

/**
 * 防护守护管理。
 *
 * 脚本职责（guard_v3.sh）：
 *  1. 检测非白名单应用占据前台
 *  2. 若存在悬浮窗层（锁机特征），立即 force-stop 该应用
 *  3. 广播通知 App 弹出无障碍覆盖层，让用户自行处置
 *
 * 这里只负责部署脚本、启停、状态查询。
 */
object GuardManager {

    private const val TAG = "GuardManager"
    private const val QT = "\u0027"

    /** 轮询间隔（秒） */
    private const val INTERVAL = 2

    private fun dir() = "/data/local/tmp/mio_guard"

    private fun scriptPath() = dir() + "/guard.sh"
    private fun flagPath() = dir() + "/enabled.flag"
    private fun pidPath() = dir() + "/guard.pid"
    private fun logPath() = dir() + "/guard.log"
    private fun whitePath() = dir() + "/white.txt"

    /** 是否有可用提权通道 */
    fun hasPrivilege(context: Context): Boolean =
        ShizukuCommandRunner.checkAvailable() || ShizukuCommandRunner.isRootAvailable()

    /** 是否运行中 */
    fun isRunning(context: Context): Boolean {
        val out = exec("test -f " + flagPath() + " && echo yes")
        return out?.contains("yes") == true
    }

    /**
     * 启动守护。
     */
    fun start(context: Context): Boolean {
        return runCatching {
            AppLogger.i(TAG, "start")

            stopInternal(context, keepFlag = true)
            exec("mkdir -p " + dir() + " && chmod 777 " + dir())

            // 写白名单
            syncWhitelist(context)

            // 写脚本
            val script = buildScript(context)
            if (!writeFile(scriptPath(), script, "755")) {
                AppLogger.e(TAG, "脚本写入失败")
                return false
            }

            // 建 flag
            exec("touch " + flagPath() + " && chmod 666 " + flagPath())

            // 启动
            exec("nohup /system/bin/sh " + scriptPath() + " >/dev/null 2>&1 &")
            Thread.sleep(800)

            val ok = isRunning(context)
            AppLogger.i(TAG, "启动结果: " + ok)
            ok
        }.getOrElse {
            AppLogger.e(TAG, "start 异常: " + it.message)
            false
        }
    }

    /**
     * 停止守护。
     */
    fun stop(context: Context): Boolean {
        return runCatching {
            AppLogger.i(TAG, "stop")
            stopInternal(context, keepFlag = false)

            Thread.sleep(400)
            val left = exec("pgrep -f mio_guard/guard.sh | wc -l")?.trim()
            AppLogger.i(TAG, "剩余进程: " + left)
            true
        }.getOrElse {
            AppLogger.e(TAG, "stop 异常: " + it.message)
            false
        }
    }

    private fun stopInternal(context: Context, keepFlag: Boolean) {
        if (!keepFlag) {
            exec("rm -f " + flagPath())
        }
        exec("kill -9 $(cat " + pidPath() + " 2>/dev/null) 2>/dev/null; rm -f " + pidPath())
        exec("pkill -9 -f mio_guard/guard.sh")
    }

    /** 同步白名单到脚本可读位置 */
    fun syncWhitelist(context: Context) {
        val list = WhitelistStore.load(context)
        val content = list.joinToString("\n")
        writeFile(whitePath(), content, "644")
    }

    /** 读取守护日志 */
    fun readLog(context: Context): String =
        exec("tail -n 80 " + logPath() + " 2>/dev/null") ?: ""

    // ============================================================
    // 脚本
    // ============================================================

    private fun buildScript(context: Context): String {
        val raw = context.assets.open("guard_v3.sh").bufferedReader().use { it.readText() }
        val pkg = context.packageName

        return raw
            .replace("__PKG__", pkg)
            .replace("__A11Y__", pkg + "/" + pkg + ".MyAccessibilityService")
            .replace("__SELF_EXTRA__", pkg)
            .replace("__FLAG__", flagPath())
            .replace("__PID__", pidPath())
            .replace("__LOG__", logPath())
            .replace("__WHITE__", whitePath())
            .replace("__INTERVAL__", INTERVAL.toString())
    }

    // ============================================================
    // Shell
    // ============================================================

    private fun writeFile(path: String, content: String, mode: String): Boolean {
        val bytes = content.toByteArray(Charsets.UTF_8)
        val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)

        exec("rm -f " + path)

        val chunk = 400
        var offset = 0
        while (offset < b64.length) {
            val end = minOf(offset + chunk, b64.length)
            val part = b64.substring(offset, end)
            exec("printf %s " + QT + part + QT + " | base64 -d >> " + path)
            offset = end
        }
        exec("chmod " + mode + " " + path)

        val size = exec("wc -c < " + path + " 2>/dev/null")?.trim()?.toIntOrNull() ?: 0
        AppLogger.i(TAG, "writeFile " + path + " 实际=" + size + " 期望=" + bytes.size)
        return size == bytes.size
    }

    private fun exec(cmd: String): String? {
        val s = ShizukuCommandRunner.execute(cmd)
        if (s != null) return s
        return ShizukuCommandRunner.executeAsRoot(cmd)
    }
}
