package mio.lock.kill.ui.md3.page.protect

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.ui.graphics.vector.ImageVector
import mio.lock.kill.ui.common.viewmodel.setting.TriggerAction
import mio.lock.kill.ui.common.viewmodel.setting.TriggerConfig
import mio.lock.kill.ui.common.viewmodel.setting.TriggerMode

/** 快捷键行图标：优先显示"最显眼"的一个 */
internal fun iconFor(cfg: TriggerConfig): ImageVector = when {
    cfg.modes.contains(TriggerMode.SHAKE) -> Icons.Filled.Vibration
    cfg.modes.contains(TriggerMode.ANY_VOLUME) -> Icons.Filled.VolumeUp
    cfg.modes.contains(TriggerMode.VOLUME_DOWN) -> Icons.Filled.VolumeDown
    else -> Icons.Filled.VolumeUp
}

/** 快捷键标题 */
internal fun triggerTitle(cfg: TriggerConfig): String {
    if (cfg.modes.isEmpty()) return "未配置触发方式"
    val parts = mutableListOf<String>()
    if (cfg.modes.contains(TriggerMode.ANY_VOLUME)) {
        parts.add("${cn(cfg.clickCount)}击任意音量键")
    } else {
        if (cfg.modes.contains(TriggerMode.VOLUME_UP)) parts.add("${cn(cfg.clickCount)}击音量加")
        if (cfg.modes.contains(TriggerMode.VOLUME_DOWN)) parts.add("${cn(cfg.clickCount)}击音量减")
    }
    if (cfg.modes.contains(TriggerMode.SHAKE)) {
        parts.add("摇晃（力度 ${cfg.shakeStrength.toInt()}）")
    }
    return parts.joinToString(" + ")
}

/** 事件文案 */
internal fun actionText(actions: List<TriggerAction>, isFull: Boolean): String {
    if (actions.isEmpty()) return "未配置事件"
    val text = actions.joinToString("、") { it.label }
    return if (isFull) {
        "对所有第三方应用执行：$text（白名单除外）"
    } else {
        "对当前应用执行：$text"
    }
}

/** 警告卡片第一行 */
internal fun buildWarningLine1(cfg: TriggerConfig): String {
    val trigger = when {
        cfg.modes.isEmpty() -> "配置触发方式"
        cfg.modes.contains(TriggerMode.SHAKE) && cfg.modes.size == 1 ->
            "摇晃设备（力度 ${cfg.shakeStrength.toInt()}）"
        cfg.modes.contains(TriggerMode.ANY_VOLUME) ->
            "按 ${cn(cfg.clickCount)} 次任意音量键"
        cfg.modes.contains(TriggerMode.VOLUME_UP) ->
            "按 ${cn(cfg.clickCount)} 次音量加"
        cfg.modes.contains(TriggerMode.VOLUME_DOWN) ->
            "按 ${cn(cfg.clickCount)} 次音量减"
        else -> "触发"
    }
    return "开启防护后请务必先 $trigger 测试是否生效。"
}

/** 全面防护提示 */
internal fun buildFullProtectionHint(cfg: TriggerConfig): String {
    val trigger = when {
        cfg.modes.isEmpty() -> "未配置"
        cfg.modes.contains(TriggerMode.SHAKE) && cfg.modes.size == 1 ->
            "摇晃设备（力度 ${cfg.shakeStrength.toInt()}）"
        cfg.modes.contains(TriggerMode.ANY_VOLUME) ->
            "${cn(cfg.clickCount)}击任意音量键"
        cfg.modes.contains(TriggerMode.VOLUME_UP) ->
            "${cn(cfg.clickCount)}击音量加"
        cfg.modes.contains(TriggerMode.VOLUME_DOWN) ->
            "${cn(cfg.clickCount)}击音量减"
        else -> "触发"
    }
    val act = if (cfg.actions.isEmpty()) "停用" else cfg.actions.joinToString("、") { it.label }
    return "$trigger 将对所有第三方应用执行「$act」，白名单中的应用除外。"
}

/** 阿拉伯数字 → 中文（1~10） */
internal fun cn(n: Int): String = when (n) {
    1 -> "一"; 2 -> "二"; 3 -> "三"; 4 -> "四"; 5 -> "五"
    6 -> "六"; 7 -> "七"; 8 -> "八"; 9 -> "九"; 10 -> "十"
    else -> n.toString()
}