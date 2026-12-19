package mio.lock.kill.ui.common.viewmodel.setting

/** 一组触发配置 */
data class TriggerConfig(
    val modes: Set<TriggerMode>,
    val clickCount: Int,        // 只对音量键生效
    val shakeStrength: Float,   // 摇晃阈值，越大越难触发
    val actions: List<TriggerAction>
) {
    fun summary(): String {
        if (modes.isEmpty()) return "未设置"
        val parts = mutableListOf<String>()
        if (modes.contains(TriggerMode.ANY_VOLUME)) {
            parts.add("${clickCount}击任意音量")
        } else {
            if (modes.contains(TriggerMode.VOLUME_UP)) parts.add("${clickCount}击音量加")
            if (modes.contains(TriggerMode.VOLUME_DOWN)) parts.add("${clickCount}击音量减")
        }
        if (modes.contains(TriggerMode.SHAKE)) {
            parts.add("摇晃（力度 ${shakeStrength.toInt()}）")
        }
        val act = if (actions.isEmpty()) "未设置事件" else actions.joinToString("、") { it.label }
        return "${parts.joinToString(" + ")} → $act"
    }

    /** 互斥校验：任意音量 与 音量加/减 不能共存 */
    fun normalized(): TriggerConfig {
        val cleanModes = modes.toMutableSet()
        if (cleanModes.contains(TriggerMode.ANY_VOLUME)) {
            cleanModes.remove(TriggerMode.VOLUME_UP)
            cleanModes.remove(TriggerMode.VOLUME_DOWN)
        }
        return copy(modes = cleanModes)
    }
}