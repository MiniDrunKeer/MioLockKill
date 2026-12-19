package mio.lock.kill.core.protect

import android.content.Context

/**
 * 救援手势与面板行为的可配置项。
 *
 * 用户要求这几项都能在界面上自己调：
 *  - 连按次数（2–10）
 *  - 按键方向（音量上 / 音量下 / 任意方向）
 *  - 触发冷却（3–60 秒）
 *  - 连按窗口（1–5 秒）
 *  - 拦截面板自动处置倒计时（5–120 秒）
 */
object RescueSettings {

    private const val KEY_FLOAT_BALL = "rescue_float_ball"
    private const val KEY_BALL_X = "rescue_ball_x"
    private const val KEY_BALL_Y = "rescue_ball_y"
    private const val KEY_BALL_SNAP = "rescue_ball_snap"
    private const val KEY_BALL_ICON_MODE = "rescue_ball_icon_mode"
    private const val KEY_BALL_ICON_PATH = "rescue_ball_icon_path"
    private const val KEY_BALL_TEXT = "rescue_ball_text"
    private const val KEY_BALL_SIZE = "rescue_ball_size"
    private const val KEY_BALL_ROTATE = "rescue_ball_rotate"
    private const val KEY_BALL_RAINBOW = "rescue_ball_rainbow"
    private const val KEY_BALL_RAINBOW_SPEED = "rescue_ball_rainbow_speed"
    private const val KEY_BALL_RING_WIDTH = "rescue_ball_ring_width"
    private const val KEY_BALL_RING_SOFT = "rescue_ball_ring_soft"


    private const val PREFS = "protect_center"

    private const val KEY_NEEDED = "rescue_needed"
    private const val KEY_MODE = "rescue_keymode"
    private const val KEY_COOLDOWN = "rescue_cooldown"
    private const val KEY_GAP = "rescue_gap"
    private const val KEY_AUTO_SEC = "auto_action_seconds"

    const val DEFAULT_NEEDED = 4
    const val DEFAULT_COOLDOWN = 5
    const val DEFAULT_GAP = 3

    /** 面板自动处置的默认倒计时。5 秒太短来不及反应，默认放宽到 15。 */
    const val DEFAULT_AUTO_SEC = 15

    /** 按键方向 */
    enum class KeyMode(val id: String, val label: String, val hint: String) {
        UP("up", "音量上键", "只认音量加"),
        DOWN("down", "音量下键", "只认音量减"),
        ANY("any", "任意音量键", "上下都算，可混合按");

        companion object {
            fun fromId(id: String?): KeyMode =
                entries.firstOrNull { it.id == id } ?: UP
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------- 次数 ----------

    fun neededClicks(context: Context): Int =
        prefs(context).getInt(KEY_NEEDED, DEFAULT_NEEDED).coerceIn(2, 10)

    fun setNeededClicks(context: Context, n: Int) {
        prefs(context).edit().putInt(KEY_NEEDED, n.coerceIn(2, 10)).apply()
    }

    // ---------- 方向 ----------

    fun keyMode(context: Context): KeyMode =
        KeyMode.fromId(prefs(context).getString(KEY_MODE, KeyMode.UP.id))

    fun setKeyMode(context: Context, mode: KeyMode) {
        prefs(context).edit().putString(KEY_MODE, mode.id).apply()
    }

    // ---------- 冷却 ----------

    fun cooldownSeconds(context: Context): Int =
        prefs(context).getInt(KEY_COOLDOWN, DEFAULT_COOLDOWN).coerceIn(3, 60)

    fun setCooldownSeconds(context: Context, s: Int) {
        prefs(context).edit().putInt(KEY_COOLDOWN, s.coerceIn(3, 60)).apply()
    }

    // ---------- 连按窗口 ----------

    fun gapSeconds(context: Context): Int =
        prefs(context).getInt(KEY_GAP, DEFAULT_GAP).coerceIn(1, 5)

    fun setGapSeconds(context: Context, s: Int) {
        prefs(context).edit().putInt(KEY_GAP, s.coerceIn(1, 5)).apply()
    }

    // ---------- 面板自动处置倒计时 ----------

    fun autoActionSeconds(context: Context): Int =
        prefs(context).getInt(KEY_AUTO_SEC, DEFAULT_AUTO_SEC).coerceIn(5, 120)

    fun setAutoActionSeconds(context: Context, s: Int) {
        prefs(context).edit().putInt(KEY_AUTO_SEC, s.coerceIn(5, 120)).apply()
    }

    /** 一句话描述，给设置卡片用 */
    fun summary(context: Context): String {
        val mode = keyMode(context).label
        return "$mode 连按 ${neededClicks(context)} 次，" +
            "${gapSeconds(context)} 秒内有效，面板 ${autoActionSeconds(context)} 秒后自动处置"
    }

    // ---------- 悬浮球 ----------

    /** 悬浮球开关：开启后常驻一个可拖动的无障碍悬浮球 */
    fun floatBallEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FLOAT_BALL, false)

    fun setFloatBallEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_FLOAT_BALL, on).apply()
    }

    /** 悬浮球上次停靠位置；-1 表示还没拖过，用默认位置 */
    fun ballX(context: Context): Int = prefs(context).getInt(KEY_BALL_X, -1)

    fun ballY(context: Context): Int = prefs(context).getInt(KEY_BALL_Y, -1)

    fun setBallPos(context: Context, x: Int, y: Int) {
        prefs(context).edit().putInt(KEY_BALL_X, x).putInt(KEY_BALL_Y, y).apply()
    }

    // ---------- 悬浮球外观与行为 ----------

    /** 松手后是否吸附到左右边缘 */
    fun ballSnapEdge(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BALL_SNAP, true)

    fun setBallSnapEdge(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_BALL_SNAP, on).apply()
    }

    /** 图标来源：内置本应用图标 / 自定义图片 / 文字 */
    fun ballIconMode(context: Context): String =
        prefs(context).getString(KEY_BALL_ICON_MODE, ICON_APP) ?: ICON_APP

    fun setBallIconMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_BALL_ICON_MODE, mode).apply()
    }

    /** 自定义图标文件路径（用户从相册选的那张） */
    fun ballIconPath(context: Context): String? =
        prefs(context).getString(KEY_BALL_ICON_PATH, null)

    fun setBallIconPath(context: Context, path: String?) {
        prefs(context).edit().putString(KEY_BALL_ICON_PATH, path).apply()
    }

    fun ballText(context: Context): String =
        prefs(context).getString(KEY_BALL_TEXT, "救") ?: "救"

    fun setBallText(context: Context, t: String) {
        prefs(context).edit().putString(KEY_BALL_TEXT, t).apply()
    }

    /** 直径（dp），40–96 */
    fun ballSize(context: Context): Int =
        prefs(context).getInt(KEY_BALL_SIZE, 52).coerceIn(40, 96)

    fun setBallSize(context: Context, v: Int) {
        prefs(context).edit().putInt(KEY_BALL_SIZE, v.coerceIn(40, 96)).apply()
    }

    /** 图标是否旋转（缓慢自转，便于一眼看到） */
    fun ballRotate(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BALL_ROTATE, false)

    fun setBallRotate(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_BALL_ROTATE, on).apply()
    }

    const val ICON_APP = "app"
    const val ICON_CUSTOM = "custom"
    const val ICON_TEXT = "text"

    /** 彩色流动边缘 */
    fun ballRainbow(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BALL_RAINBOW, false)

    fun setBallRainbow(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_BALL_RAINBOW, on).apply()
    }

    /** 彩虹流动速度：每秒旋转多少度，30–360 */
    fun ballRainbowSpeed(context: Context): Int =
        prefs(context).getInt(KEY_BALL_RAINBOW_SPEED, 120).coerceIn(30, 360)

    fun setBallRainbowSpeed(context: Context, deg: Int) {
        prefs(context).edit().putInt(KEY_BALL_RAINBOW_SPEED, deg.coerceIn(30, 360)).apply()
    }

    /** 边框宽度：占球直径的百分比，3–20 */
    fun ballRingWidth(context: Context): Int =
        prefs(context).getInt(KEY_BALL_RING_WIDTH, 10).coerceIn(3, 20)

    fun setBallRingWidth(context: Context, pct: Int) {
        prefs(context).edit().putInt(KEY_BALL_RING_WIDTH, pct.coerceIn(3, 20)).apply()
    }

    /** 颜色柔和程度：0=浓烈原色，100=接近淡雅的粉彩，0–100 */
    fun ballRingSoft(context: Context): Int =
        prefs(context).getInt(KEY_BALL_RING_SOFT, 0).coerceIn(0, 100)

    fun setBallRingSoft(context: Context, v: Int) {
        prefs(context).edit().putInt(KEY_BALL_RING_SOFT, v.coerceIn(0, 100)).apply()
    }
}
