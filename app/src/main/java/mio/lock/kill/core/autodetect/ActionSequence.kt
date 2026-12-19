package mio.lock.kill.core.autodetect

import mio.lock.kill.core.shell.ShizukuCommandRunner
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 一次动作执行序列。
 *
 * 对应 UI 端"处理方式"配置里的顺序，例如："force_stop → delete"。
 * 支持的动作：
 * - force_stop  强制停止
 * - freeze      冻结
 * - suspend     挂起
 * - delete      卸载
 */
object ActionSequence {

    private const val TAG = "ActionSequence"

    const val FORCE_STOP = "force_stop"
    const val FREEZE = "freeze"
    const val SUSPEND = "suspend"
    const val DELETE = "delete"

    /** 默认序列 */
    private val DEFAULT = listOf(FORCE_STOP, DELETE)

    /**
     * 从 SharedPreferences 的字符串解析（逗号分隔）。
     */
    fun parse(str: String?): List<String> {
        if (str.isNullOrBlank()) return DEFAULT
        val list = str.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return if (list.isEmpty()) DEFAULT else list
    }

    /**
     * 执行一串动作。
     *
     * @return 结果三元组：anySuccess / deleted
     */
    fun execute(pkg: String, actions: List<String>): ExecuteResult {
        AppLogger.i(TAG, "开始处理: $pkg")
        AppLogger.i(TAG, "事件序列: ${actions.joinToString(" → ")}")

        var anySuccess = false
        var deleted = false

        for (action in actions) {
            when (action) {
                FORCE_STOP -> {
                    val r = ShizukuCommandRunner.execute("am force-stop $pkg")
                    AppLogger.i(TAG, "  [强制停止] → ${r?.ifBlank { "(成功)" } ?: "(失败)"}")
                    anySuccess = true
                }

                FREEZE -> {
                    val r = ShizukuCommandRunner.execute("pm disable-user --user 0 $pkg")
                    val ok = r != null
                            && !r.contains("Error", ignoreCase = true)
                            && !r.contains("Unknown", ignoreCase = true)
                    AppLogger.i(TAG, "  [冻结] → ${r?.ifBlank { "(成功)" } ?: "(失败)"}")
                    if (ok) anySuccess = true
                }

                SUSPEND -> {
                    var r = ShizukuCommandRunner.execute("pm suspend --user 0 $pkg")
                    var ok = r != null
                            && !r.contains("Unknown", ignoreCase = true)
                            && !r.contains("Error", ignoreCase = true)
                            && !r.contains("not found", ignoreCase = true)

                    if (!ok) {
                        r = ShizukuCommandRunner.execute("pm hide $pkg")
                        ok = r != null
                                && !r.contains("Unknown", ignoreCase = true)
                                && !r.contains("Error", ignoreCase = true)
                        AppLogger.i(TAG, "  [挂起] pm hide → ${r?.ifBlank { "(成功)" } ?: "(失败)"}")
                    } else {
                        AppLogger.i(TAG, "  [挂起] pm suspend → ${r?.ifBlank { "(成功)" } ?: "(失败)"}")
                    }
                    if (ok) anySuccess = true
                }

                DELETE -> {
                    val r = ShizukuCommandRunner.execute("pm uninstall $pkg")
                    val ok = r?.lowercase()?.contains("success") == true
                    AppLogger.i(TAG, "  [删除] → ${r ?: "(失败)"}")
                    if (ok) {
                        anySuccess = true
                        deleted = true
                        AppLogger.i(TAG, "  删除成功，后续事件跳过")
                        break
                    }
                }
            }

            try { Thread.sleep(300) } catch (e: Exception) {}
        }

        return ExecuteResult(anySuccess, deleted)
    }

    data class ExecuteResult(
        val anySuccess: Boolean,
        val deleted: Boolean
    )
}