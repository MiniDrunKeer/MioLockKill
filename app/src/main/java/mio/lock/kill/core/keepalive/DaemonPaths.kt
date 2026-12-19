package mio.lock.kill.core.keepalive

import android.content.Context

object DaemonPaths {

    private const val ROOT = "/data/local/tmp"

    /**
     * 每个 App 独立目录：
     *  原版    -> /data/local/tmp/mio_lock_kill/
     *  随机化  -> /data/local/tmp/com_xxx_random/
     */
    fun dir(context: Context): String {
        val safe = context.packageName
            .replace(".", "_")
            .replace("/", "_")
            .replace(":", "_")
        return "$ROOT/$safe"
    }

    // ===== keepalive =====
    fun keepAliveFlag(context: Context, scope: String) = "${dir(context)}/keep_alive_${scope}.flag"
    fun keepAliveConf(context: Context, scope: String) = "${dir(context)}/keep_alive_${scope}.conf"
    fun keepAliveScript(context: Context, scope: String) = "${dir(context)}/keep_alive_${scope}.sh"
    fun keepAliveLog(context: Context, scope: String) = "${dir(context)}/keep_alive_${scope}.log"

    // ===== trigger lock =====
    fun triggerLock(context: Context) = "${dir(context)}/mio_trigger.lock"

    // ===== fake safe mode =====
    fun fakeSafeModeFlag(context: Context) = "${dir(context)}/fake_safe_mode.flag"
    fun fakeSafeModeScript(context: Context) = "${dir(context)}/fake_safe_mode.sh"
    fun fakeSafeModeLog(context: Context) = "${dir(context)}/fake_safe_mode.log"
}