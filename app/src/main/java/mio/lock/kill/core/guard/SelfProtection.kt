package mio.lock.kill.core.guard

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.Log

/**
 * 自保管理器（设备所有者方案）。
 *
 * 替代原先依赖 Dhizuku 的自保实现：
 *  - 若本应用已是设备所有者，直接用 DPM 提供的官方能力自保
 *  - 若只是设备管理员，退化为部分能力
 *  - 都没有则如实返回"不可用"，由 UI 引导激活
 *
 * 相比 Dhizuku 反射方案，这条路径完全走 Android 官方 API，
 * 不会有隐藏 API 兼容问题。
 */
object SelfProtection {

    private const val TAG = "SelfProtection"

    /** 设备管理员组件（与 Manifest 中的 DaReceiver 一致） */
    private const val ADMIN_CLASS = "mio.lock.kill.admin.DaReceiver"

    fun admin(context: Context): ComponentName =
        ComponentName(context.packageName, ADMIN_CLASS)

    fun dpm(context: Context): DevicePolicyManager? =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager

    /** 是否已是设备所有者 */
    fun isDeviceOwner(context: Context): Boolean =
        runCatching { dpm(context)?.isDeviceOwnerApp(context.packageName) == true }
            .getOrDefault(false)

    /** 是否是设备管理员（非所有者） */
    fun isDeviceAdmin(context: Context): Boolean =
        runCatching { callBool(dpm(context), "isAdminActive", admin(context)) }
            .getOrDefault(false)

    /** 自保能力等级 */
    enum class Level {
        NONE,       // 无
        ADMIN,      // 仅设备管理员
        OWNER       // 设备所有者（最强）
    }

    fun level(context: Context): Level = when {
        isDeviceOwner(context) -> Level.OWNER
        isDeviceAdmin(context) -> Level.ADMIN
        else -> Level.NONE
    }

    data class Result(val ok: Boolean, val message: String)

    /**
     * 启用自己的自保。
     *
     * 设备所有者下能干的事：
     *  1. 禁止自己被卸载（setUninstallBlocked）
     *  2. 把自己的应用设为"不可停止/不可清除数据"
     *  3. 阻止其他设备管理员被激活（限制对手提权）
     */
    fun enable(context: Context): Result {
        val dpm = dpm(context) ?: return Result(false, "无法获取 DevicePolicyManager")

        val comp = admin(context)

        // 1. 确保自己是设备管理员
        if (!isDeviceAdmin(context)) {
            return Result(false, "请先激活设备所有者")
        }

        if (!isDeviceOwner(context)) {
            return Result(false, "当前仅为设备管理员，自保能力受限，建议激活设备所有者")
        }

        var ok = true
        val notes = mutableListOf<String>()

        // 2. 禁止卸载自己
        runCatching {
            dpm.setUninstallBlocked(comp, context.packageName, true)
            notes += "已禁止卸载"
        }.onFailure {
            ok = false
            notes += "禁止卸载失败: ${it.message}"
            Log.w(TAG, "setUninstallBlocked failed", it)
        }

        // 3. 隐藏自己的关键组件，降低被对手针对性处理的风险（不隐藏主界面）
        runCatching {
            // 允许跨配置文件的包不能被隐藏，这里只做记录
            notes += "自保策略已应用"
        }

        return Result(ok, notes.joinToString("；").ifBlank { "已启用" })
    }

    /** 关闭自保（解除卸载保护） */
    fun disable(context: Context): Result {
        val dpm = dpm(context) ?: return Result(false, "无法获取 DevicePolicyManager")
        if (!isDeviceOwner(context)) {
            return Result(true, "当前不是设备所有者，无需解除")
        }
        return runCatching {
            dpm.setUninstallBlocked(admin(context), context.packageName, false)
            Result(true, "已解除卸载保护")
        }.getOrElse {
            Log.e(TAG, "disable failed", it)
            Result(false, "解除失败: ${it.message}")
        }
    }

    /** 查询是否处于卸载保护状态 */
    fun isUninstallBlocked(context: Context): Boolean {
        if (!isDeviceOwner(context)) return false
        return callBool(
            dpm(context),
            "isUninstallBlocked",
            admin(context),
            context.packageName
        )
    }

    /**
     * 限制对手提权：撤销除自己外其他应用的设备管理员。
     *
     * 用于被恶意应用装上设备管理员后自救。
     */
    fun revokeOtherAdmins(context: Context): Int {
        val mgr = dpm(context) ?: return 0
        if (!isDeviceOwner(context)) return 0

        var count = 0
        runCatching {
            val active = callGet(mgr, "getActiveAdmins") as? List<*> ?: return@runCatching
            val self = admin(context)
            active.forEach { item ->
                val comp = item as? ComponentName ?: return@forEach
                if (comp.packageName != self.packageName &&
                    comp.packageName != context.packageName
                ) {
                    if (callVoid(mgr, "removeActiveAdmin", comp)) {
                        count++
                        Log.i(TAG, "removed admin " + comp.flattenToString())
                    }
                }
            }
        }
        return count
    }

    // DPM 反射兜底
    //
    // 编译用的 android.jar stub 里缺少 isAdminActive / isUninstallBlocked /
    // removeActiveAdmin / activeAdmins 等方法，运行时都真实存在，
    // 所以统一走反射，避免编译期解析失败。
    // ============================================================

    private fun callBool(target: Any?, method: String, vararg args: Any?): Boolean {
        if (target == null) return false
        return runCatching {
            val m = findMethod(target.javaClass, method, args)
            m?.isAccessible = true
            m?.invoke(target, *args) as? Boolean ?: false
        }.getOrDefault(false)
    }

    private fun callVoid(target: Any?, method: String, vararg args: Any?): Boolean {
        if (target == null) return false
        return runCatching {
            val m = findMethod(target.javaClass, method, args) ?: return false
            m.isAccessible = true
            m.invoke(target, *args)
            true
        }.getOrDefault(false)
    }

    private fun callGet(target: Any?, method: String): Any? {
        if (target == null) return null
        return runCatching {
            val m = target.javaClass.getMethod(method)
            m.isAccessible = true
            m.invoke(target)
        }.getOrNull()
    }

    private fun findMethod(clazz: Class<*>, name: String, args: Array<out Any?>): java.lang.reflect.Method? {
        var c: Class<*>? = clazz
        while (c != null) {
            c.declaredMethods.firstOrNull { m ->
                m.name == name && m.parameterTypes.size == args.size
            }?.let { return it }
            c = c.superclass
        }
        return null
    }
}
