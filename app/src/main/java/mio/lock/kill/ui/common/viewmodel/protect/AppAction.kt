package mio.lock.kill.ui.common.viewmodel.protect

/**
 * 应用处理事件
 */
enum class AppAction(val key: String, val label: String, val description: String) {
    FORCE_STOP("force_stop", "强杀", "杀掉应用进程（临时）"),
    FREEZE("freeze", "冻结", "禁用应用（无法启动）"),
    SUSPEND("suspend", "挂起", "挂起应用（Android 7+）"),
    DELETE("delete", "删除", "卸载应用");

    companion object {
        fun fromKey(key: String): AppAction? = entries.firstOrNull { it.key == key }

        fun defaultSequence(): List<AppAction> = listOf(FORCE_STOP, DELETE)

        fun parseSequence(str: String?): List<AppAction> {
            if (str.isNullOrBlank()) return defaultSequence()
            return str.split(",")
                .mapNotNull { fromKey(it.trim()) }
                .ifEmpty { defaultSequence() }
        }

        fun serializeSequence(actions: List<AppAction>): String {
            return actions.joinToString(",") { it.key }
        }
    }
}
