package mio.lock.kill.ui.common.effect

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.ui.graphics.vector.ImageVector
import dalvik.system.DexFile
import java.util.Enumeration

/** 拦截特效统一接口，ui.effect 包下的具体实现类都要实现它 */
interface BlockEffect {
    val id: String
    val displayName: String
    val description: String
    fun show(context: Context, type: BlockEffectType, durationMs: Long = 5000)
    fun dismiss()
}

/** 拦截效果类型（所有特效共享） */
enum class BlockEffectType(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val slot: ColorSlot
) {
    DELETE("已拦截", "应用已成功卸载", Icons.Rounded.Delete, ColorSlot.ERROR),
    DISABLE("已禁用", "应用已暂时停用", Icons.Rounded.PauseCircle, ColorSlot.TERTIARY),
    FULL("全面防护", "所有第三方应用已停止", Icons.Rounded.Shield, ColorSlot.PRIMARY)
}

enum class ColorSlot { PRIMARY, TERTIARY, ERROR }

/**
 * 特效注册表。运行时扫 dex，自动发现 ui.effect 包下所有实现 BlockEffect 的类。
 * 新增特效只要把 .kt 丢进这个包，无需任何手动注册。
 */
object BlockEffectRegistry {

    private const val TAG = "BlockEffectRegistry"
    private const val PACKAGE_PREFIX = "mio.lock.kill.ui.common.effect"
    private const val PREFS_NAME = "lock_killer_settings"
    private const val KEY_SELECTED_EFFECT = "selected_block_effect"

    private var cachedEffects: List<BlockEffect>? = null

    fun getAllEffects(context: Context): List<BlockEffect> {
        cachedEffects?.let { return it }

        val result = mutableListOf<BlockEffect>()
        val classLoader = BlockEffectRegistry::class.java.classLoader

        val exclude = setOf(
            BlockEffect::class.java.name,
            BlockEffectRegistry::class.java.name,
            BlockEffectType::class.java.name,
            ColorSlot::class.java.name
        )

        try {
            val dexFile = DexFile(context.applicationInfo.sourceDir)
            val entries: Enumeration<String> = dexFile.entries()

            while (entries.hasMoreElements()) {
                val className = entries.nextElement()

                if (!className.startsWith("$PACKAGE_PREFIX.")) continue
                if (className.contains('$')) continue
                if (className in exclude) continue

                try {
                    val clazz = Class.forName(className, false, classLoader)
                    if (!BlockEffect::class.java.isAssignableFrom(clazz)) continue
                    if (clazz.isInterface) continue
                    if (java.lang.reflect.Modifier.isAbstract(clazz.modifiers)) continue

                    val instance = clazz.getDeclaredConstructor().newInstance() as BlockEffect
                    result.add(instance)
                } catch (_: Throwable) {
                    // 忽略单个失败
                }
            }
            dexFile.close()
        } catch (e: Exception) {
            android.util.Log.e(TAG, "扫描 dex 失败: ${e.message}")
        }

        val sorted = result.sortedBy { it.displayName }
        cachedEffects = sorted
        return sorted
    }

    fun findById(context: Context, id: String): BlockEffect? =
        getAllEffects(context).firstOrNull { it.id == id }

    fun getSelectedId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_SELECTED_EFFECT, null)
        if (saved != null && findById(context, saved) != null) return saved
        return getAllEffects(context).firstOrNull()?.id ?: ""
    }

    fun getSelected(context: Context): BlockEffect? {
        val id = getSelectedId(context)
        return findById(context, id)
    }

    fun setSelected(context: Context, id: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_EFFECT, id)
            .apply()
    }

    fun invalidateCache() {
        cachedEffects = null
    }
}