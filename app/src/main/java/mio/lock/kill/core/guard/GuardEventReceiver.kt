package mio.lock.kill.core.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * 守护事件接收器。
 *
 * 守护脚本通过广播把处置事件回传，UI 订阅后实时展示。
 */
class GuardEventReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return

        val target = intent.getStringExtra("target") ?: return
        val state = intent.getStringExtra("state") ?: ""
        val action = intent.getStringExtra("action") ?: ""

        Log.i(TAG, "guard event: target=$target, state=$state, action=$action")

        val event = GuardEvent(
            target = target,
            state = state,
            action = action,
            timestamp = System.currentTimeMillis()
        )

        // 存入最近事件缓存，供 UI 读取
        GuardEventBus.publish(event)

        // 高优先级事件弹通知
        if (action == "uninstalled" || action == "stopped") {
            runCatching { GuardNotifier.notifyEvent(context, event) }
        }
    }

    companion object {
        private const val TAG = "GuardEventReceiver"

        const val ACTION = "mio.lock.kill.GUARD_EVENT"
    }
}

data class GuardEvent(
    val target: String,
    val state: String,
    val action: String,
    val timestamp: Long
)

/**
 * 守护事件总线（进程内）。
 */
object GuardEventBus {

    private const val MAX = 50
    private val events = ArrayDeque<GuardEvent>(MAX)

    private val listeners = mutableSetOf<(GuardEvent) -> Unit>()

    fun publish(event: GuardEvent) {
        synchronized(events) {
            events.addFirst(event)
            while (events.size > MAX) events.removeLast()
        }
        synchronized(listeners) {
            listeners.toList().forEach { runCatching { it(event) } }
        }
    }

    fun recent(): List<GuardEvent> = synchronized(events) { events.toList() }

    fun addListener(listener: (GuardEvent) -> Unit) {
        synchronized(listeners) { listeners.add(listener) }
    }

    fun removeListener(listener: (GuardEvent) -> Unit) {
        synchronized(listeners) { listeners.remove(listener) }
    }

    fun clear() = synchronized(events) { events.clear() }
}
