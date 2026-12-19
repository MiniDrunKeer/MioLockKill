package mio.lock.kill.core.safemode

import android.content.Context
import mio.lock.kill.core.shell.ShizukuHelper
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import roro.stellar.Stellar
import java.io.BufferedReader
import java.io.InputStreamReader

object FakeSafeModeKiller {

    private const val TAG = "FakeSafeModeKiller"

    fun killApp(context: Context, pkg: String) {
        try {
            val hasRoot = isRoot()
            val hasShizuku = ShizukuHelper.isAvailable()

            if (!hasRoot && !hasShizuku) {
                AppLogger.w(TAG, "无 Root/Shizuku，无法杀 $pkg")
                return
            }

            // am force-stop + kill -9 双保险
            val cmd = "am force-stop $pkg; kill -9 \$(pidof $pkg) 2>/dev/null"
            if (hasRoot) execViaRoot(cmd) else execViaShizuku(cmd)
            AppLogger.i(TAG, "击杀 $pkg 完成")
        } catch (e: Exception) {
            AppLogger.e(TAG, "击杀失败: ${e.message}")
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

    private fun execViaRoot(cmd: String): String? {
        return try {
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
        } catch (e: Exception) {
            AppLogger.e(TAG, "execViaRoot 失败: ${e.message}")
            null
        }
    }

    /**
     * ★ 直接调用 Stellar.newProcess，不再反射 rikka.shizuku
     */
    private fun execViaShizuku(cmd: String): String? {
        return try {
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
        } catch (e: Exception) {
            AppLogger.e(TAG, "execViaShizuku 失败: ${e.message}")
            null
        }
    }
}