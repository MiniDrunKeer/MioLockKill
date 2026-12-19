package mio.lock.kill.ui.common.viewmodel.log

object Log {

    const val VERBOSE = 2
    const val DEBUG = 3
    const val INFO = 4
    const val WARN = 5
    const val ERROR = 6
    const val ASSERT = 7

    @JvmStatic
    fun v(tag: String, msg: String) = AppLogger.d(tag, msg)

    @JvmStatic
    fun v(tag: String, msg: String, tr: Throwable) =
        AppLogger.d(tag, "$msg\n${tr.stackTraceToString()}")

    @JvmStatic
    fun d(tag: String, msg: String) = AppLogger.d(tag, msg)

    @JvmStatic
    fun d(tag: String, msg: String, tr: Throwable) =
        AppLogger.d(tag, "$msg\n${tr.stackTraceToString()}")

    @JvmStatic
    fun i(tag: String, msg: String) = AppLogger.i(tag, msg)

    @JvmStatic
    fun i(tag: String, msg: String, tr: Throwable) =
        AppLogger.i(tag, "$msg\n${tr.stackTraceToString()}")

    @JvmStatic
    fun w(tag: String, msg: String) = AppLogger.w(tag, msg)

    @JvmStatic
    fun w(tag: String, msg: String, tr: Throwable) =
        AppLogger.w(tag, "$msg\n${tr.stackTraceToString()}")

    @JvmStatic
    fun w(tag: String, tr: Throwable) = AppLogger.w(tag, tr.stackTraceToString())

    @JvmStatic
    fun e(tag: String, msg: String) = AppLogger.e(tag, msg)

    @JvmStatic
    fun e(tag: String, msg: String, tr: Throwable) =
        AppLogger.e(tag, "$msg\n${tr.stackTraceToString()}")

    @JvmStatic
    fun e(tag: String, tr: Throwable) = AppLogger.e(tag, tr.stackTraceToString())

    @JvmStatic
    fun wtf(tag: String, msg: String) = AppLogger.e(tag, "[WTF] $msg")

    @JvmStatic
    fun wtf(tag: String, msg: String, tr: Throwable) =
        AppLogger.e(tag, "[WTF] $msg\n${tr.stackTraceToString()}")

    @JvmStatic
    fun println(priority: Int, tag: String, msg: String) = AppLogger.d(tag, msg)

    @JvmStatic
    fun getStackTraceString(tr: Throwable): String = tr.stackTraceToString()

    @JvmStatic
    fun isLoggable(tag: String, level: Int): Boolean = true
}