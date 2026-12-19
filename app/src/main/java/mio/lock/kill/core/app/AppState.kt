package mio.lock.kill.core.app

import android.util.Log
import mio.lock.kill.core.shell.ShizukuCommandRunner

data class AppStateSet(
    val disabled: Set<String> = emptySet(),
    val suspended: Set<String> = emptySet(),
    val hidden: Set<String> = emptySet()
)

object AppState {

    private const val TAG = "AppState"

    fun loadAll(
        packageNames: List<String>,
        onProgress: ((done: Int, total: Int) -> Unit)? = null
    ): AppStateSet {
        Log.d(TAG, "===== loadAll 开始，包数=${packageNames.size} =====")

        val hasShizuku = ShizukuCommandRunner.checkAvailable()
        val hasRoot = ShizukuCommandRunner.isRootAvailable()
        if (!hasShizuku && !hasRoot) {
            Log.e(TAG, "既没有 Shizuku 也没有 Root，无法检测")
            return AppStateSet()
        }

        // 1. disabled：一次 pm list
        val disabled = disabledPackages()
        Log.d(TAG, "disabled 数量=${disabled.size}")

        // 2. 一次 dumpsys package，拉全部
        onProgress?.invoke(0, packageNames.size)
        val dump = runCmd("dumpsys package")
        if (dump.isNullOrBlank()) {
            Log.w(TAG, "dumpsys package 输出为空")
            return AppStateSet(disabled, emptySet(), emptySet())
        }

        // 3. 按 "Package [" 切段
        val suspended = mutableSetOf<String>()
        val hidden = mutableSetOf<String>()

        val needle = "Package ["
        var cursor = 0
        var index = 0
        val total = packageNames.size
        val pkgSet = packageNames.toHashSet()

        while (true) {
            val start = dump.indexOf(needle, cursor)
            if (start < 0) break
            val nameStart = start + needle.length
            val nameEnd = dump.indexOf(']', nameStart)
            if (nameEnd < 0) break
            val pkg = dump.substring(nameStart, nameEnd).trim()
            val next = dump.indexOf(needle, nameEnd)
            val body = if (next < 0) dump.substring(nameEnd) else dump.substring(nameEnd, next)

            if (pkg in pkgSet) {
                if (isSuspended(body)) suspended.add(pkg)
                if (isHidden(body)) hidden.add(pkg)
                index++
                onProgress?.invoke(index, total)
            }
            cursor = if (next < 0) dump.length else next
        }

        Log.d(TAG, "===== 结果: disabled=${disabled.size} suspended=${suspended.size} hidden=${hidden.size} =====")
        return AppStateSet(disabled, suspended, hidden)
    }

    fun disabledPackages(): Set<String> {
        val cmd = "pm list packages -d"
        val out = runCmd(cmd)
        if (out.isNullOrBlank()) return emptySet()
        return out.lineSequence()
            .filter { it.startsWith("package:") }
            .map { it.removePrefix("package:").trim() }
            .toSet()
    }

    private fun isSuspended(dumpsys: String): Boolean {
        val lower = dumpsys.lowercase()
        return lower.contains("suspended=true") || lower.contains("suspended: true")
    }

    private fun isHidden(dumpsys: String): Boolean {
        val lower = dumpsys.lowercase()
        return lower.contains("hidden=true") || lower.contains("hidden: true")
    }

    private fun runCmd(cmd: String): String? {
        val result = when {
            ShizukuCommandRunner.checkAvailable() -> {
                Log.v(TAG, "执行(Shizuku): $cmd")
                ShizukuCommandRunner.execute(cmd)
            }
            ShizukuCommandRunner.isRootAvailable() -> {
                Log.v(TAG, "执行(Root): $cmd")
                ShizukuCommandRunner.executeAsRoot(cmd)
            }
            else -> {
                Log.e(TAG, "无执行通道: $cmd")
                null
            }
        }
        return result
    }
}
