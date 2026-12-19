package mio.lock.kill.ui.md3.page.protect.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 防护模式。
 *
 * 现在只保留「自动」一种：
 *   普通模式（只保护指定包名）和全面模式（批量处置全部第三方应用）
 *   都已经移除，防护界面默认且只有自动防护。
 *
 * 枚举仍然保留 index 字段，是为了兼容已有代码里按 index 取值的地方；
 * 自动固定在 2，避免历史 SharedPreferences 里的旧值把界面带到不存在的模式。
 */
enum class GuardMode(
    val index: Int,
    val label: String,
    val description: String,
    val icon: ImageVector
) {
    Auto(2, "自动", "识别并处置可疑锁机", Icons.Outlined.Tune);

    companion object {
        /** 唯一可用模式 */
        val DEFAULT = Auto

        /** 按 index 取，取不到一律回落到自动 */
        fun of(index: Int): GuardMode =
            entries.firstOrNull { it.index == index } ?: DEFAULT
    }
}
