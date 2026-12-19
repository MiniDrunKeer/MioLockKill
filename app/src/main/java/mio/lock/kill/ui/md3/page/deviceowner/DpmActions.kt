package mio.lock.kill.ui.md3.page.deviceowner

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.lang.reflect.Method

/**
 * 设备策略能力封装。
 *
 * 统一通过反射调用 DevicePolicyManager 的方法。
 *
 * 之所以全部走反射而不是直接调用：
 *  本项目用 minSdk 26 编译，DPM 里大量策略方法带有 @RequiresApi 标注或属于隐藏 API，
 *  直接引用会在编译期报 Unresolved reference。反射在运行期才解析，
 *  既能编过，也能真机按实际可用性判断。
 */
object DpmActions {

    data class R(val ok: Boolean, val msg: String = "")

    private const val ADMIN_CLASS = "mio.lock.kill.admin.DaReceiver"

    fun admin(ctx: Context) = ComponentName(ctx.packageName, ADMIN_CLASS)

    fun dpm(ctx: Context) =
        ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    /** 反射调用一个 DPM 方法，返回是否成功 */
    private fun call(
        ctx: Context,
        name: String,
        vararg args: Any?
    ): Any? {
        val manager = dpm(ctx)
        // 先按方法名 + 参数个数匹配
        var method: Method? = manager.javaClass.methods.firstOrNull {
            it.name == name && it.parameterCount == args.size
        }
        // 再按方法名 + 参数类型兼容匹配（有些重载参数个数相同但类型不同）
        if (method == null) {
            method = manager.javaClass.methods.firstOrNull { m ->
                if (m.name != name) return@firstOrNull false
                if (m.parameterCount != args.size) return@firstOrNull false
                m.parameterTypes.indices.all { i ->
                    val want = m.parameterTypes[i]
                    val got = args[i]
                    when {
                        got == null -> !want.isPrimitive
                        want.isPrimitive -> want == got.javaClass ||
                            (want == Boolean::class.javaPrimitiveType && got is Boolean) ||
                            (want == Int::class.javaPrimitiveType && got is Int) ||
                            (want == Long::class.javaPrimitiveType && got is Long)
                        else -> want.isAssignableFrom(got.javaClass)
                    }
                }
            }
        }
        if (method == null) {
            android.util.Log.e("DpmActions", "no method $name/${args.size}")
            throw NoSuchMethodException("$name/${args.size}")
        }
        method.isAccessible = true
        return try {
            val r = method.invoke(manager, *args)
            android.util.Log.i(
                "DpmActions",
                "$name(${args.joinToString(",") { it?.toString() ?: "null" }}) -> $r"
            )
            r
        } catch (e: java.lang.reflect.InvocationTargetException) {
            val c = e.targetException ?: e
            android.util.Log.e("DpmActions", "$name 失败: ${c.javaClass.name}: ${c.message}")
            throw c
        }
    }

    private fun callOr(ctx: Context, name: String, vararg args: Any?): R =
        runCatching { call(ctx, name, *args); R(true) }
            .getOrElse { R(false, "${it.javaClass.simpleName}: ${it.message}") }

    private fun readBool(ctx: Context, name: String, vararg args: Any?): Boolean =
        runCatching { call(ctx, name, *args) as? Boolean ?: false }
            .onFailure {
                android.util.Log.e("DpmActions", "readBool $name 失败: ${it.message}")
            }
            .getOrDefault(false)

    private fun readList(ctx: Context, name: String, vararg args: Any?): Set<String> =
        runCatching {
            (call(ctx, name, *args) as? List<*>)?.filterIsInstance<String>()?.toSet()
                ?: emptySet()
        }.getOrDefault(emptySet())

    /** 第三方应用的策略状态 */
    data class AppPolicy(
        val packageName: String,
        val label: String,
        val icon: android.graphics.Bitmap?,
        val installedAt: Long,
        val sizeBytes: Long,
        val hidden: Boolean,
        val suspended: Boolean,
        val uninstallBlocked: Boolean,
        val userControlDisabled: Boolean,
        val meteredDisabled: Boolean,
        val userDataRetained: Boolean,
        val hasRestrictions: Boolean,
        val isSystem: Boolean,
    )

    // ---------------------------------------------------------------- 全局限制

    enum class GlobalRestriction(val key: String, val label: String, val desc: String) {
        FACTORY_RESET("no_factory_reset", "禁止恢复出厂", "阻止在设置中执行恢复出厂设置"),
        SAFE_BOOT("no_safe_boot", "禁止安全模式", "阻止进入安全模式绕过防护"),
        ADD_USER("no_add_user", "禁止添加用户", "阻止创建新的用户或访客"),
        DEBUGGING_FEATURES("no_debugging_features", "禁止 USB 调试", "关闭开发者选项与 adb 调试"),
        CONFIG_WIFI("no_config_wifi", "禁止修改 Wi-Fi", "阻止连接或修改 Wi-Fi 配置"),
        BLUETOOTH("no_bluetooth", "禁止蓝牙", "完全关闭蓝牙"),
        SHARE_LOCATION("no_share_location", "禁止共享定位", "阻止向应用共享位置"),
        SMS("no_sms", "禁止发送短信", "阻止应用发送短信"),
        OUTGOING_CALLS("no_outgoing_calls", "禁止拨打电话", "阻止发起通话"),
        NETWORK_RESET("no_network_reset", "禁止重置网络", "阻止在设置中重置网络"),
        ADJUST_VOLUME("no_adjust_volume", "禁止调节音量", "锁定音量，阻止用户修改"),
        INSTALL_APPS("no_install_apps", "禁止安装应用", "阻止用户安装任何应用"),
        UNINSTALL_APPS("no_uninstall_apps", "禁止卸载应用", "阻止用户卸载应用"),
        CREATE_WINDOWS("no_create_windows", "禁止悬浮窗", "阻止创建覆盖窗口，防钓鱼"),
        SYSTEM_UPDATE("no_system_update", "禁止系统更新", "阻止 OTA 更新"),
        MOUNT_PHYSICAL_MEDIA("no_physical_media", "禁止外置存储", "阻止挂载 SD 卡"),
        AMBIENT_DISPLAY("no_ambient_display", "禁止息屏显示", "关闭抬手亮屏与 AOD"),
    }

    suspend fun queryGlobalRestrictions(ctx: Context): Set<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bundle = call(ctx, "getUserRestrictions", admin(ctx)) as? android.os.Bundle
                ?: return@runCatching emptySet<String>()
            bundle.keySet().filter { k ->
                runCatching { bundle.getBoolean(k) }.getOrDefault(false)
            }.toSet()
        }.getOrDefault(emptySet())
    }

    suspend fun setGlobalRestriction(ctx: Context, key: String, enabled: Boolean): R =
        withContext(Dispatchers.IO) {
            callOr(
                ctx,
                if (enabled) "addUserRestriction" else "clearUserRestriction",
                admin(ctx), key
            )
        }

    // ---------------------------------------------------------------- 硬件开关

    suspend fun isCameraDisabled(ctx: Context) = withContext(Dispatchers.IO) {
        readBool(ctx, "getCameraDisabled", admin(ctx))
    }

    suspend fun setCameraDisabled(ctx: Context, disabled: Boolean): R = withContext(Dispatchers.IO) {
        callOr(ctx, "setCameraDisabled", admin(ctx), disabled)
    }

    suspend fun isScreenCaptureDisabled(ctx: Context) = withContext(Dispatchers.IO) {
        readBool(ctx, "getScreenCaptureDisabled", admin(ctx))
    }

    suspend fun setScreenCaptureDisabled(ctx: Context, disabled: Boolean): R =
        withContext(Dispatchers.IO) {
            callOr(ctx, "setScreenCaptureDisabled", admin(ctx), disabled)
        }

    /**
     * 状态栏是否被禁用。
     *
     * 注意：isStatusBarDisabled() 是**无参**方法，
     * 与 setStatusBarDisabled(ComponentName, boolean) 的参数个数不同。
     * 之前误传了 admin 参数，反射按"方法名+参数个数"匹配必然失败，
     * 导致读回永远 false、开关点了会弹回去。
     */
    suspend fun isStatusBarDisabled(ctx: Context) = withContext(Dispatchers.IO) {
        readBool(ctx, "isStatusBarDisabled")
    }

    suspend fun setStatusBarDisabled(ctx: Context, disabled: Boolean): R =
        withContext(Dispatchers.IO) {
            callOr(ctx, "setStatusBarDisabled", admin(ctx), disabled)
        }

    // ---------------------------------------------------------------- 应用级

    suspend fun setApplicationHidden(ctx: Context, pkg: String, hidden: Boolean): R =
        withContext(Dispatchers.IO) { callOr(ctx, "setApplicationHidden", admin(ctx), pkg, hidden) }

    suspend fun isAppHidden(ctx: Context, pkg: String) = withContext(Dispatchers.IO) {
        readBool(ctx, "isApplicationHidden", admin(ctx), pkg)
    }

    suspend fun setPackagesSuspended(ctx: Context, pkgs: List<String>, suspended: Boolean): R =
        withContext(Dispatchers.IO) {
            callOr(
                ctx, "setPackagesSuspended", admin(ctx), pkgs.toTypedArray(), suspended
            )
        }

    suspend fun getSuspendedPackages(ctx: Context): Set<String> = withContext(Dispatchers.IO) {
        readList(ctx, "getSuspendedPackages", admin(ctx))
    }

    suspend fun setUninstallBlocked(ctx: Context, pkg: String, blocked: Boolean): R =
        withContext(Dispatchers.IO) {
            callOr(ctx, "setUninstallBlocked", admin(ctx), pkg, blocked)
        }

    suspend fun isUninstallBlocked(ctx: Context, pkg: String) = withContext(Dispatchers.IO) {
        readBool(ctx, "isUninstallBlocked", admin(ctx), pkg)
    }

    suspend fun getUserControlDisabled(ctx: Context): Set<String> = withContext(Dispatchers.IO) {
        readList(ctx, "getUserControlDisabledPackages", admin(ctx))
    }

    suspend fun setUserControlDisabled(
        ctx: Context, current: Set<String>, pkg: String, on: Boolean
    ): R = withContext(Dispatchers.IO) {
        val next = (if (on) current + pkg else current - pkg).toList()
        callOr(ctx, "setUserControlDisabledPackages", admin(ctx), next)
    }

    suspend fun getMeteredDisabled(ctx: Context): Set<String> = withContext(Dispatchers.IO) {
        readList(ctx, "getMeteredDataDisabledPackages", admin(ctx))
    }

    suspend fun setMeteredDisabled(
        ctx: Context, current: Set<String>, pkg: String, on: Boolean
    ): R = withContext(Dispatchers.IO) {
        val next = (if (on) current + pkg else current - pkg).toList()
        callOr(ctx, "setMeteredDataDisabledPackages", admin(ctx), next)
    }

    /**
     * 卸载后保留数据。
     *
     * Android 没有直接开关，用 setKeepUninstalledPackages 让 DPM 记住该包，
     * 同时把选择持久化到本地，便于界面回显。
     */
    suspend fun getRetained(ctx: Context): Set<String> = withContext(Dispatchers.IO) {
        ctx.getSharedPreferences(PREF_RETAIN, Context.MODE_PRIVATE)
            .getStringSet(PREF_RETAIN, emptySet()) ?: emptySet()
    }

    suspend fun setRetainData(
        ctx: Context, current: Set<String>, pkg: String, on: Boolean
    ): R = withContext(Dispatchers.IO) {
        val next = if (on) current + pkg else current - pkg
        val res = callOr(
            ctx, "setKeepUninstalledPackages", admin(ctx), next.toList()
        )
        if (res.ok) {
            ctx.getSharedPreferences(PREF_RETAIN, Context.MODE_PRIVATE)
                .edit().putStringSet(PREF_RETAIN, next).apply()
        }
        res
    }

    suspend fun clearAppData(ctx: Context, pkg: String): R = withContext(Dispatchers.IO) {
        runCatching {
            // clearApplicationUserData(admin, pkg, executor, listener) —— executor 传 null 即同步
            val manager = dpm(ctx)
            val m = manager.javaClass.methods.firstOrNull {
                it.name == "clearApplicationUserData" && it.parameterCount == 4
            } ?: throw NoSuchMethodException("clearApplicationUserData")
            m.isAccessible = true
            val flag = if (m.parameterTypes[2].name == "java.util.concurrent.Executor") 0 else 0
            m.invoke(manager, admin(ctx), pkg, null, null)
            R(true)
        }.getOrElse { R(false, "${it.javaClass.simpleName}: ${it.message}") }
    }

    suspend fun setManagedConfig(ctx: Context, pkg: String, bundle: android.os.Bundle): R =
        withContext(Dispatchers.IO) {
            callOr(ctx, "setApplicationRestrictions", admin(ctx), pkg, bundle)
        }

    suspend fun getManagedConfig(ctx: Context, pkg: String): android.os.Bundle =
        withContext(Dispatchers.IO) {
            runCatching {
                call(ctx, "getApplicationRestrictions", admin(ctx), pkg) as? android.os.Bundle
                    ?: android.os.Bundle()
            }.getOrDefault(android.os.Bundle())
        }

    suspend fun hasManagedConfig(ctx: Context, pkg: String) = withContext(Dispatchers.IO) {
        getManagedConfig(ctx, pkg).isEmpty().not()
    }

    private const val PREF_RETAIN = "mio_retain_data"
}
