package mio.lock.kill.ui.common.viewmodel.log

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object AppLogger {

    private const val MAX_BUFFER = 5000

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _isRecording = MutableStateFlow(true)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private var nextId = 0L

    fun setRecording(enabled: Boolean) {
        _isRecording.value = enabled
    }

    fun toggleRecording() {
        _isRecording.value = !_isRecording.value
    }

    fun log(level: LogLevel, tag: String, message: String) {
        if (!_isRecording.value) return
        val entry = LogEntry(
            id = nextId++,
            timestamp = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message
        )
        _logs.update { current ->
            val next = current + entry
            if (next.size > MAX_BUFFER) next.takeLast(MAX_BUFFER) else next
        }
        when (level) {
            LogLevel.DEBUG -> android.util.Log.d(tag, message)
            LogLevel.INFO -> android.util.Log.i(tag, message)
            LogLevel.WARN -> android.util.Log.w(tag, message)
            LogLevel.ERROR -> android.util.Log.e(tag, message)
        }
    }

    fun d(tag: String, message: String) = log(LogLevel.DEBUG, tag, message)
    fun i(tag: String, message: String) = log(LogLevel.INFO, tag, message)
    fun w(tag: String, message: String) = log(LogLevel.WARN, tag, message)
    fun e(tag: String, message: String) = log(LogLevel.ERROR, tag, message)

    fun clear() {
        _logs.value = emptyList()
    }

    fun exportText(): String =
        _logs.value.joinToString(separator = "\n") { it.toLine() }
}