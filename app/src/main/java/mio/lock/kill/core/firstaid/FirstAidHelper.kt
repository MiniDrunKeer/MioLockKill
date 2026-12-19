package mio.lock.kill.core.firstaid

import android.content.Context
import android.util.Log
import roro.stellar.Stellar
import java.io.File

/**
 * 急救箱核心逻辑。
 *
 * 流程：
 *   1. 把 assets/first_aid.sh 落到 filesDir
 *   2. 优先 Stellar 执行，失败或不可用则走 Root
 *   3. 返回脚本输出
 *
 * 不涉及任何 UI。调用方只需拿输出做日志/展示。
 */
object FirstAidHelper {

    private const val TAG = "FirstAidHelper"
    private const val SCRIPT_NAME = "first_aid.sh"

    fun runFirstAidScript(context: Context): String {
        // 1. 落盘
        val script = prepareScript(context) ?: return "❌ 脚本准备失败"

        // 2. 尝试 Stellar
        try {
            if (Stellar.pingBinder() && Stellar.checkSelfPermission()) {
                Log.i(TAG, "使用 Stellar 执行脚本")
                return execViaStellar(script.absolutePath)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Stellar 执行失败，尝试 Root", t)
        }

        // 3. 尝试 Root
        try {
            Log.i(TAG, "使用 Root 执行脚本")
            return execViaRoot(script.absolutePath)
        } catch (t: Throwable) {
            Log.e(TAG, "Root 执行失败", t)
            return "❌ 无法执行：Stellar 不可用且 Root 授权失败\n${t.message}"
        }
    }

    fun canRunScript(): Boolean {
        try {
            if (Stellar.pingBinder() && Stellar.checkSelfPermission()) return true
        } catch (_: Throwable) {}
        return try {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            p.waitFor() == 0
        } catch (_: Throwable) {
            false
        }
    }

    // ==================== 内部 ====================

    private fun prepareScript(context: Context): File? {
        return try {
            val out = File(context.filesDir, SCRIPT_NAME)
            context.assets.open(SCRIPT_NAME).use { input ->
                out.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            out.setReadable(true, false)
            out.setExecutable(true, false)
            out
        } catch (t: Throwable) {
            Log.e(TAG, "写出脚本失败", t)
            null
        }
    }

    /** Stellar 执行 */
    private fun execViaStellar(scriptPath: String): String {
        val cmd: Array<String?> = arrayOf("sh", scriptPath)
        val p = Stellar.newProcess(cmd, null, null)
        return readProcess(p)
    }

    /** Root 执行 */
    private fun execViaRoot(scriptPath: String): String {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "sh $scriptPath"))
        return readProcess(p)
    }

    /** 读进程输出 */
    private fun readProcess(p: Process): String {
        val stdout = p.inputStream.bufferedReader().readText()
        val stderr = p.errorStream.bufferedReader().readText()
        val code = p.waitFor()
        return buildString {
            if (stdout.isNotBlank()) append(stdout)
            if (stderr.isNotBlank()) {
                if (isNotEmpty()) append("\n")
                append(stderr)
            }
            append("\n\n[exit=$code]")
        }
    }
}