package mio.lock.kill.core.guard

import android.content.Context
import android.util.Log

/**
 * 自保兼容层。
 *
 * 早期依赖第三方权限框架反射 Binder 的实现已完全移除，统一收敛到
 * [SelfProtection]（设备所有者 / 设备管理员官方能力）。
 *
 * 保留本对象只是为了不打断既有调用方，方法签名保持不变。
 */
@Deprecated("已统一到 core.guard.SelfProtection")
object SelfProtectionManager {

    private const val TAG = "SelfProtectionCompat"

    /** 权限是否已授予。统一方案下等价于是否具备设备所有者。 */
    fun isPermissionGranted(): Boolean = false

    /** 请求权限。统一方案无需单独授权，直接回调当前状态。 */
    fun requestPermission(onResult: (Boolean) -> Unit) {
        Log.i(TAG, "requestPermission 已忽略，自保走设备所有者")
        onResult(false)
    }

    /** 设置卸载保护 */
    fun setUninstallBlocked(context: Context, blocked: Boolean): Boolean {
        if (blocked) return SelfProtection.enable(context).ok
        return SelfProtection.disable(context).ok
    }

    /** 当前是否处于自保状态 */
    fun isEnabled(context: Context): Boolean =
        SelfProtection.isDeviceOwner(context) || SelfProtection.isDeviceAdmin(context)

    /** 开启自保 */
    fun enable(context: Context, onResult: (Boolean) -> Unit) {
        val r = SelfProtection.enable(context)
        Log.i(TAG, "enable: success=" + r.ok + " msg=" + r.message)
        onResult(r.ok)
    }

    /** 关闭自保 */
    fun disable(context: Context, onResult: (Boolean) -> Unit) {
        val r = SelfProtection.disable(context)
        Log.i(TAG, "disable: success=" + r.ok + " msg=" + r.message)
        onResult(r.ok)
    }

    /** 本地状态复位，只清除本地标记，不动系统策略 */
    fun forceResetLocal(context: Context) {
        Log.i(TAG, "forceResetLocal: 统一方案无需本地复位")
    }
}
