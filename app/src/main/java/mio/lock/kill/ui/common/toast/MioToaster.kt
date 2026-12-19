package mio.lock.kill.ui.common.toast

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import com.dokar.sonner.ToastType
import com.dokar.sonner.Toaster
import com.dokar.sonner.ToasterState
import com.dokar.sonner.rememberToasterState

object MioToasterHolder {

    private val stack = ArrayDeque<ToasterState>()

    private const val MAX_TOASTS = 5
    private val ids = ArrayDeque<Long>()
    private var nextId = 1L

    private fun current(): ToasterState? = stack.lastOrNull()

    internal fun push(state: ToasterState) {
        stack.addLast(state)
    }

    internal fun pop(state: ToasterState) {
        stack.remove(state)
    }

    fun show(message: String, type: ToastType = ToastType.Normal) {
        val realType = if (type == ToastType.Normal) {
            when {
                message.contains("失败") || message.contains("错误") || message.contains("无法") -> ToastType.Error
                message.contains("完成") || message.contains("成功") || message.contains("已") -> ToastType.Success
                message.contains("请") || message.contains("未") -> ToastType.Warning
                else -> ToastType.Normal
            }
        } else type
        val s = current() ?: return
        while (ids.size >= MAX_TOASTS) {
            val old = ids.removeFirst()
            s.dismiss(old)
        }
        val id = nextId++
        ids.addLast(id)
        s.show(message = message, id = id, type = realType)
    }

    fun success(message: String) = show(message, ToastType.Success)
    fun error(message: String) = show(message, ToastType.Error)
    fun warning(message: String) = show(message, ToastType.Warning)
    fun info(message: String) = show(message, ToastType.Info)
}

@Composable
fun MioToasterHost(content: @Composable () -> Unit) {
    val toaster = rememberToasterState()

    DisposableEffect(toaster) {
        MioToasterHolder.push(toaster)
        onDispose { MioToasterHolder.pop(toaster) }
    }

    Box {
        content()
        Toaster(
            state = toaster,
            alignment = Alignment.TopCenter,
            showCloseButton = true,
            richColors = true,
        )
    }
}
