package mio.lock.kill.core.app

import mio.lock.kill.core.shell.ShizukuCommandRunner

object AppManager {

    private const val SELF_PKG = "mio.lock.kill"

    /** 是否跳过自己（自保开关打开时跳过） */
    private var protectSelf: Boolean = false

    fun setProtectSelf(enabled: Boolean) {
        protectSelf = enabled
    }

    private fun isSelf(pkg: String): Boolean {
        return protectSelf && pkg == SELF_PKG
    }

    private fun run(cmd: String): Boolean {
        val out = when {
            ShizukuCommandRunner.checkAvailable() -> ShizukuCommandRunner.execute(cmd)
            ShizukuCommandRunner.isRootAvailable() -> ShizukuCommandRunner.executeAsRoot(cmd)
            else -> null
        } ?: return false
        return !out.contains("Exception", true) && !out.contains("Failure", true)
    }

    fun freeze(pkg: String): Boolean {
        if (isSelf(pkg)) return false
        return run("pm disable-user --user 0 $pkg")
    }

    fun unfreeze(pkg: String): Boolean {
        return run("pm enable $pkg")
    }

    fun suspend(pkg: String): Boolean {
        if (isSelf(pkg)) return false
        return run("pm suspend --user 0 $pkg")
    }

    fun unsuspend(pkg: String): Boolean {
        return run("pm unsuspend --user 0 $pkg")
    }

    fun hide(pkg: String): Boolean {
        if (isSelf(pkg)) return false
        return run("pm hide $pkg")
    }

    fun unhide(pkg: String): Boolean {
        return run("pm unhide $pkg")
    }

    fun uninstall(pkg: String): Boolean {
        if (isSelf(pkg)) return false
        return run("pm uninstall --user 0 $pkg")
    }

    fun forceUninstall(pkg: String): Boolean {
        if (isSelf(pkg)) return false
        freeze(pkg)
        suspend(pkg)
        return uninstall(pkg)
    }

    fun restoreNormal(pkg: String): Boolean {
        val a = unfreeze(pkg)
        val b = unsuspend(pkg)
        val c = unhide(pkg)
        return a || b || c
    }
}
