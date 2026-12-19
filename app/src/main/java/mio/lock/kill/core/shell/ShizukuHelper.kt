package mio.lock.kill.core.shell

import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import roro.stellar.Stellar

/**
 * Shell 命令执行工具（走 Stellar 通道）。
 */
object ShizukuHelper {

    private const val TAG = "ShizukuHelper"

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
            AppLogger.e(TAG, "执行失败: ${e.message}")
            null
        }
    }

    fun isAvailable(): Boolean = StellarAuth.isMyService()
}