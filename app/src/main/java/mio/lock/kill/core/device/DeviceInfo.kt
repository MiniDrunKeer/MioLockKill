package mio.lock.kill.core.device

import android.content.Context
import android.os.Build
import mio.lock.kill.BuildConfig

/**
 * 设备信息采集（反馈页「一键获取机型」）。
 *
 * 只输出排查问题真正需要的那几项，一行一条，方便直接贴进反馈框。
 * 机型标题使用英文方括号 [机型]，与反馈排版保持一致。
 */
object DeviceInfo {

    fun collect(context: Context): String {
        val abis = Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { Build.CPU_ABI }
        val patch = orUnknown(Build.VERSION.SECURITY_PATCH)
        val root = if (hasRootMark()) "有痕迹" else "无"

        return buildString {
            appendLine("[机型]" + deviceName())
            appendLine("[安卓版本]Android " + Build.VERSION.RELEASE + " [API " + Build.VERSION.SDK_INT + "]")
            appendLine("[系统版本]" + systemVersion())
            appendLine("[ROM]" + romVersion())
            appendLine("[内核]" + kernelVersion())
            appendLine("[架构]" + abis)
            appendLine("[安全补丁]" + patch)
            appendLine("[Root]" + root)
            append("[应用版本]" + BuildConfig.VERSION_NAME + " [" + BuildConfig.VERSION_CODE + "]")
        }
    }

    /** 机型：厂商 + 型号 [内测代号]，如 OnePlus PLK110 [23] */
    private fun deviceName(): String {
        val base = (Build.MANUFACTURER + " " + Build.MODEL).replaceFirstChar { it.uppercase() }
        val sku = runCatching {
            Build::class.java.getField("ODM_SKU").get(null) as String
        }.getOrDefault("")
        return if (sku.isNotBlank()) base + " [" + sku + "]" else base
    }

    /** 系统版本，如 PLK110_16.0.10.500(CN01) */
    private fun systemVersion(): String = orUnknown(Build.DISPLAY.ifBlank { Build.ID })

    /** ROM 版本，优先读厂商属性 */
    private fun romVersion(): String {
        val props = listOf(
            "ro.build.version.ota",
            "ro.build.version.incremental",
            "ro.system.build.version.incremental"
        )
        for (p in props) {
            val v = sysProp(p)
            if (v.isNotBlank() && v != "unknown") return v
        }
        return systemVersion()
    }

    /** 内核版本 */
    fun kernelVersion(): String = runCatching {
        java.io.File("/proc/version").readText().trim()
    }.getOrElse { "Linux " + orUnknown(System.getProperty("os.version")) }

    private fun sysProp(key: String): String = runCatching {
        val c = Class.forName("android.os.SystemProperties")
        val m = c.getMethod("get", String::class.java)
        (m.invoke(null, key) as? String).orEmpty()
    }.getOrDefault("")

    private fun hasRootMark(): Boolean =
        listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/data/adb/magisk")
            .any { runCatching { java.io.File(it).exists() }.getOrDefault(false) }

    private fun orUnknown(v: String?): String =
        v?.takeIf { it.isNotBlank() && it != "unknown" } ?: "未知"
}
