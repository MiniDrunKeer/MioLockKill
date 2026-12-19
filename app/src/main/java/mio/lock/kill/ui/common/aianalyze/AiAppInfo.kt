package mio.lock.kill.ui.common.aianalyze

data class AiAppInfo(
    val packageName: String,
    val appName: String,
    val isSystem: Boolean,
    val installTime: Long,
    val hasOverlay: Boolean,
    val hasAccessibility: Boolean,
    val hasDeviceAdmin: Boolean,
    val hasSms: Boolean,
    val hasLocation: Boolean,
    val hasContacts: Boolean,
    val hasCamera: Boolean,
    val hasRecord: Boolean,
    val isEnabled: Boolean,
) {
    val dangerScore: Int
        get() = (if (hasOverlay) 3 else 0) +
                (if (hasAccessibility) 5 else 0) +
                (if (hasDeviceAdmin) 5 else 0) +
                (if (hasSms) 2 else 0) +
                (if (hasLocation) 1 else 0) +
                (if (hasContacts) 2 else 0) +
                (if (hasCamera) 1 else 0) +
                (if (hasRecord) 1 else 0)

    val tags: List<DangerTag>
        get() = buildList {
            if (hasOverlay) add(DangerTag.Overlay)
            if (hasAccessibility) add(DangerTag.Accessibility)
            if (hasDeviceAdmin) add(DangerTag.DeviceAdmin)
            if (hasSms) add(DangerTag.Sms)
            if (hasLocation) add(DangerTag.Location)
            if (hasContacts) add(DangerTag.Contacts)
            if (hasCamera) add(DangerTag.Camera)
            if (hasRecord) add(DangerTag.Record)
        }
}

enum class DangerTag(val label: String) {
    Overlay("悬浮窗"),
    Accessibility("无障碍"),
    DeviceAdmin("设备管理"),
    Sms("短信"),
    Location("定位"),
    Contacts("通讯录"),
    Camera("相机"),
    Record("录音"),
}

enum class AiAppFilter(val label: String) {
    ALL("全部"),
    DANGER("高危"),
    OVERLAY("悬浮窗"),
    ACCESSIBILITY("无障碍"),
    DEVICE_ADMIN("设备管理"),
}

enum class AiAppSort(val label: String) {
    RECENT("最近安装"),
    DANGER("危险度"),
    NAME("名称"),
}
