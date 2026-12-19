package mio.lock.kill.ui

enum class UiStyle(val label: String) {
    MD3("Material 3"),
    MIUIX("Miuix")
}

enum class ThemeMode(val label: String) {
    LIGHT("亮色模式"),
    DARK("暗色模式"),
    SYSTEM("跟随系统")
}

data class ThemeSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val useMonetSeed: Boolean = false,
    /** 种子色 ARGB，0 表示未设置 */
    val monetSeedColor: Int = 0
)