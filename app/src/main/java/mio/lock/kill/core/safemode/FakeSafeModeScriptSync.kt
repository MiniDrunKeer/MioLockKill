package mio.lock.kill.core.safemode

import android.content.Context
import android.util.Base64
import mio.lock.kill.core.keepalive.DaemonPaths
import mio.lock.kill.core.shell.ShizukuHelper
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import roro.stellar.Stellar
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

object FakeSafeModeScriptSync {

    private const val TAG = "FakeSafeModeSync"

    fun syncAndEnable(context: Context) {
        try {
            val daemonDir = DaemonPaths.dir(context)
            val scriptName = "fake_safe_mode.sh"
            val flagName = "fake_safe_mode.flag"

            val appScript = File(context.filesDir, scriptName)
            appScript.writeText(FakeSafeModeDaemonScript.build(context))

            val b64 = Base64.encodeToString(appScript.readBytes(), Base64.NO_WRAP)
            val dScript = "$daemonDir/$scriptName"
            val dFlag = "$daemonDir/$flagName"

            val hasRoot = isRoot()
            val hasShizuku = ShizukuHelper.isAvailable()
            if (!hasRoot && !hasShizuku) {
                AppLogger.e(TAG, "无 Root/Shizuku，无法同步")
                return
            }

            runCmd("pkill -f '$dScript' 2>/dev/null", hasRoot)
            Thread.sleep(200)

            val writeCmd = buildString {
                append("mkdir -p $daemonDir && chmod 771 $daemonDir && ")
                append("echo '$b64' | base64 -d > $dScript && ")
                append("chmod 755 $dScript && ")
                append("echo 1 > $dFlag && ")
                append("chmod 644 $dFlag")
            }
            val writeOut = runCmd(writeCmd, hasRoot)
            AppLogger.i(TAG, "写入结果: '${writeOut ?: "(null)"}'")

            Thread {
                try {
                    runCmd("sh $dScript", hasRoot)
                    AppLogger.i(TAG, "脚本已启动")
                } catch (e: Exception) {
                    AppLogger.e(TAG, "启动脚本失败: ${e.message}")
                }
            }.start()

        } catch (e: Exception) {
            AppLogger.e(TAG, "同步失败: ${e.message}")
        }
    }

    fun disable(context: Context) {
        try {
            val daemonDir = DaemonPaths.dir(context)
            val dFlag = "$daemonDir/fake_safe_mode.flag"
            val dScript = "$daemonDir/fake_safe_mode.sh"
            val hasRoot = isRoot()

            runCmd("rm -f $dFlag", hasRoot)
            runCmd("pkill -f '$dScript' 2>/dev/null", hasRoot)

            AppLogger.i(TAG, "伪安全模式已关闭")
        } catch (e: Exception) {
            AppLogger.e(TAG, "关闭失败: ${e.message}")
        }
    }

    private fun isRoot(): Boolean {
        return try {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "echo root-ok"))
            val reader = BufferedReader(InputStreamReader(p.inputStream))
            val line = reader.readLine()
            reader.close()
            p.waitFor()
            line == "root-ok"
        } catch (e: Exception) {
            false
        }
    }

    /**
     * ★ 非 Root 走 Stellar.newProcess，不再反射 rikka.shizuku
     */
    private fun runCmd(cmd: String, useRoot: Boolean): String? {
        return try {
            if (useRoot) {
                val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
                val reader = BufferedReader(InputStreamReader(p.inputStream))
                val sb = StringBuilder()
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    sb.append(line).append("\n")
                }
                reader.close()
                p.waitFor()
                sb.toString().trim()
            } else {
                if (!Stellar.pingBinder()) {
                    AppLogger.e(TAG, "Stellar binder 未连接")
                    return null
                }
                val process = Stellar.newProcess(arrayOf("sh", "-c", cmd), null, null)
                    ?: run {
                        AppLogger.e(TAG, "Stellar.newProcess 返回 null")
                        return null
                    }
                val reader = BufferedReader(InputStreamReader(process.inputStream))
                val sb = StringBuilder()
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    sb.append(line).append("\n")
                }
                reader.close()
                process.waitFor()
                sb.toString().trim()
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "执行失败: ${e.message}")
            null
        }
    }
}