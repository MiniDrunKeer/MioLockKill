package mio.lock.kill.core.shell

import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import roro.stellar.Stellar
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.InputStreamReader

/**
 * Shell 命令执行封装。
 * 支持两种提权通道：
 *  - Stellar（shell 权限）
 *  - Root（su 完整权限）
 */
object ShizukuCommandRunner {

    private const val TAG = "ShizukuCommandRunner"
    private const val SELF_SERVICE = "mio.lock.kill/mio.lock.kill.MyAccessibilityService"

    // ============ Root ============

    fun isRootAvailable(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec("su")
            val os = DataOutputStream(process.outputStream)
            os.writeBytes("id\n")
            os.writeBytes("exit\n")
            os.flush()
            process.waitFor() == 0
        } catch (e: Exception) {
            false
        }
    }

    fun executeAsRoot(command: String): String? {
        return try {
            val process = Runtime.getRuntime().exec("su")
            val os = DataOutputStream(process.outputStream)
            os.writeBytes(command + "\n")
            os.writeBytes("exit\n")
            os.flush()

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
            AppLogger.e(TAG, "Root 执行失败: ${e.message}")
            null
        }
    }

    fun enableAccessibilityViaRoot(): Boolean {
        if (!isRootAvailable()) {
            AppLogger.w(TAG, "Root 不可用")
            return false
        }

        val current = executeAsRoot("settings get secure enabled_accessibility_services")?.trim() ?: ""
        val newValue = when {
            current.isEmpty() || current == "null" -> SELF_SERVICE
            current.contains(SELF_SERVICE) -> {
                AppLogger.i(TAG, "Root: 无障碍已开启")
                return true
            }
            else -> "$current:$SELF_SERVICE"
        }

        executeAsRoot("settings put secure enabled_accessibility_services '$newValue'")
        executeAsRoot("settings put secure accessibility_enabled 1")

        val ok = isAccessibilityEnabled()
        AppLogger.i(TAG, "enableAccessibilityViaRoot result=$ok")
        return ok
    }

    // ============ Stellar ============

    fun checkAvailable(): Boolean = StellarAuth.isMyService()

    fun execute(command: String): String? {
        if (!StellarAuth.isMyService()) {
            AppLogger.w(TAG, "execute: 不是本 App 的 Stellar 服务，跳过")
            return null
        }
        return try {
            val p = Stellar.newProcess(arrayOf("sh", "-c", command), null, null)
            val out = p.inputStream.bufferedReader().readText().trim()
            p.waitFor()
            out
        } catch (e: Exception) {
            AppLogger.e(TAG, "Stellar 执行失败: ${e.message}")
            null
        }
    }

    fun isAccessibilityEnabled(): Boolean {
        var output = execute("settings get secure enabled_accessibility_services")
        if (output.isNullOrEmpty()) {
            output = executeAsRoot("settings get secure enabled_accessibility_services")
        }
        return output?.contains(SELF_SERVICE) == true
    }

    fun enableAccessibility(): Boolean {
        if (isRootAvailable()) {
            AppLogger.i(TAG, "尝试用 Root 开启无障碍")
            if (enableAccessibilityViaRoot()) {
                AppLogger.i(TAG, "Root 开启无障碍 成功")
                return true
            }
            AppLogger.w(TAG, "Root 开启失败，尝试 Stellar")
        }

        if (checkAvailable()) {
            AppLogger.i(TAG, "尝试用 Stellar 开启 无障碍")
            val current = (execute("settings get secure enabled_accessibility_services") ?: "").trim()
            val newValue = when {
                current.isEmpty() || current == "null" -> SELF_SERVICE
                current.contains(SELF_SERVICE) -> {
                    AppLogger.i(TAG, "Stellar: 无障碍已开启")
                    return true
                }
                else -> "$current:$SELF_SERVICE"
            }
            execute("settings put secure enabled_accessibility_services $newValue")
            execute("settings put secure accessibility_enabled 1")
            val ok = isAccessibilityEnabled()
            AppLogger.i(TAG, "Stellar 开启无障碍 result=$ok")
            return ok
        }

        AppLogger.w(TAG, "既没有 Root 也没有 Stellar，无法自动开启")
        return false
    }
}