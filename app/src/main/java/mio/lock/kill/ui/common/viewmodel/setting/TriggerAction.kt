package mio.lock.kill.ui.common.viewmodel.setting

/** 触发事件类型 */
enum class TriggerAction(val label: String, val desc: String, val key: String) {
    DISABLE("停用", "停止应用进程（应用仍在）", "disable"),
    FREEZE("冻结", "应用从桌面消失，如同未安装", "freeze"),
    SUSPEND("挂起", "挂起应用，恢复较慢", "suspend"),
    DELETE("删除", "卸载应用（不可恢复）", "delete"),
    SAFE_MODE("伪安全模式", "开启/关闭持续击杀非白名单进程，再次触发切换", "safe_mode");

    companion object {
        fun fromKey(k: String?): TriggerAction? = entries.firstOrNull { it.key == k }
    }
}