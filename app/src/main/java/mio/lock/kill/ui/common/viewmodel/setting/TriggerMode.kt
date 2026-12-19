package mio.lock.kill.ui.common.viewmodel.setting

/** 触发按键类型 */
enum class TriggerMode(val label: String, val key: String) {
    VOLUME_UP("音量加", "volume_up"),
    VOLUME_DOWN("音量减", "volume_down"),
    ANY_VOLUME("任意音量", "any_volume"),
    SHAKE("摇晃触发", "shake");

    companion object {
        fun fromKey(k: String?): TriggerMode? = entries.firstOrNull { it.key == k }
    }
}