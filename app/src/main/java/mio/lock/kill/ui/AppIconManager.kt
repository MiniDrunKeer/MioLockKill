package mio.lock.kill.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.util.Log

/**
 * 桌面图标切换。
 *
 * 原理：Android 不允许运行期直接改 application/activity 的 icon 资源，
 * 标准做法是给同一个 MainActivity 挂多个 activity-alias，每个 alias 用不同图标，
 * 然后通过 PackageManager 只启用其中一个 alias（其余禁用）。
 *
 * 注意：启停 alias 会导致系统刷新该应用的桌面快捷方式，
 * 部分启动器可能会把图标移到桌面末尾，这是系统行为，无法避免。
 */
enum class AppIcon(
    val key: String,
    val label: String,
    val drawableName: String,
    val aliasClass: String
) {
    DEFAULT("icon", "默认图标", "icon", "mio.lock.kill.icon.IconDefault"),
    ULTRA("ultra", "Ultra", "ultra", "mio.lock.kill.icon.IconUltra"),
    ZAKKO("zakko", "Zakko", "zakko", "mio.lock.kill.icon.IconZakko"),
    OLD("old", "旧图标", "old", "mio.lock.kill.icon.IconOld");

    companion object {
        fun fromKey(key: String?): AppIcon =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

object AppIconManager {

    private const val TAG = "AppIconManager"
    private const val PREFS = "lock_killer_settings"
    private const val KEY_ICON = "app_icon"

    /** 当前图标，Compose 可观察 */
    var current by mutableStateOf(AppIcon.DEFAULT)
        private set

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        current = AppIcon.fromKey(prefs.getString(KEY_ICON, AppIcon.DEFAULT.key))
    }

    /**
     * 切换到指定图标。
     *
     * @return true 表示所有 alias 的启停都成功
     */
    fun setIcon(target: AppIcon): Boolean {
        val ctx = appContext ?: return false
        val pm = ctx.packageManager
        val pkg = ctx.packageName

        // 先把目标之外的别名全部禁用，再启用目标，减少桌面图标“空窗期”
        var ok = true
        AppIcon.entries.forEach { icon ->
            val comp = ComponentName(pkg, icon.aliasClass)
            val enable = icon == target
            val newState = if (enable) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val r = runCatching {
                pm.setComponentEnabledSetting(comp, newState, PackageManager.DONT_KILL_APP)
            }
            if (r.isFailure) {
                ok = false
                Log.e(TAG, "切换 alias 失败: ${icon.aliasClass}", r.exceptionOrNull())
            }
        }

        if (ok) {
            current = target
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_ICON, target.key).apply()
        }
        return ok
    }

    /** 该图标资源是否存在于当前 apk（防止资源被误删后选项仍然可选） */
    fun isAvailable(context: Context, icon: AppIcon): Boolean =
        context.resources.getIdentifier(icon.drawableName, "drawable", context.packageName) != 0
}
