package mio.lock.kill.ui.common.viewmodel.log

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel(val label: String, val tag: String) {
    DEBUG("调试", "D"),
    INFO("信息", "I"),
    WARN("警告", "W"),
    ERROR("错误", "E")
}

data class LogEntry(
    val id: Long,
    val timestamp: Long,
    val level: LogLevel,
    val tag: String,
    val message: String
) {
    fun formattedTime(pattern: String = "HH:mm:ss.SSS"): String =
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestamp))

    fun toLine(): String =
        "${formattedTime("yyyy-MM-dd HH:mm:ss.SSS")} [${level.tag}] [$tag] $message"
}