package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.core.quarantine.QuarantineStore
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 隔离区守护（脚本侧）。
 *
 * 没有设备所有者时的关键补充：
 *  名单内应用一旦被解冻，脚本 1 秒内 force-stop + 重新冻结，
 *  同时累计"解冻次数"。超过上限就交给 App 强制删除。
 */
object ProtectQuarantine {

    private const val TAG = "ProtectQuarantine"

    const val ACTION_REFREEZE = "mio.lock.kill.core.quarantine.REFREEZE"
    const val ACTION_RELEASE_LIMIT = "mio.lock.kill.core.quarantine.RELEASE_LIMIT"

    /** 允许被解冻的次数上限，超过就强制删除 */
    const val MAX_BREAK = 5

    val root: String get() = ProtectPaths.root + "/quarantine"
    val script: String get() = root + "/sh/quarantine.sh"
    val flag: String get() = root + "/quarantine.flag"
    val log: String get() = root + "/quarantine.log"
    val pidFile: String get() = root + "/quarantine.pid"
    val lockFile: String get() = root + "/quarantine.lock"
    val listFile: String get() = root + "/list.txt"
    val countDir: String get() = root + "/counts"

    fun hasPrivilege(): Boolean = FreezeAbility.hasShell()

    fun isRunning(context: Context): Boolean = ScriptIo.aliveByLock(lockFile)

    fun currentList(context: Context): List<String> =
        QuarantineStore.load(context).map { it.packageName }.filter { it.isNotBlank() }

    /** 读取某包被解冻的次数 */
    fun breakCount(pkg: String): Int =
        ScriptIo.exec("cat $countDir/$pkg 2>/dev/null")?.trim()?.toIntOrNull() ?: 0

    /** 清零某包的解冻计数（重新隔离 / 解除隔离时用） */
    fun resetCount(pkg: String) {
        ScriptIo.remove("$countDir/$pkg")
    }

    fun resetAllCounts() {
        ScriptIo.exec("rm -f $countDir/* 2>/dev/null")
    }

    /** 同步名单，并保证守护在跑 */
    fun sync(context: Context): Boolean {
        val list = currentList(context)

        ScriptIo.ensureDir(ProtectPaths.root)
        ScriptIo.ensureDir(root)
        ScriptIo.ensureDir(countDir)
        ScriptIo.write(listFile, list.joinToString("\n"), "644")
        AppLogger.i(TAG, "名单同步: ${list.size} 个")

        return if (isRunning(context)) true else start(context)
    }

    fun start(context: Context): Boolean {
        if (!hasPrivilege()) {
            AppLogger.w(TAG, "无 Shell 通道，无法启动隔离守护")
            return false
        }
        if (isRunning(context)) return true

        return runCatching {
            ScriptIo.ensureDir(ProtectPaths.root)
            ScriptIo.ensureDir(root)
            ScriptIo.ensureDir(countDir)
            ScriptIo.remove(lockFile)

            val content = ProtectQuarantineGen.raw()
                .replace("__PKG__", context.packageName)
                .replace("__FLAG__", flag)
                .replace("__LOG__", log)
                .replace("__RUN__", root)
                .replace("__LIST__", listFile)
                .replace("__PID__", pidFile)
                .replace("__LOCK__", lockFile)
                .replace("__COUNTDIR__", countDir)
                .replace("__MAXBREAK__", MAX_BREAK.toString())

            if (!ScriptIo.write(script, content, "755")) return false

            ScriptIo.touch(flag)
            ScriptIo.launchDetached(script)
            Thread.sleep(1000)

            val ok = isRunning(context)
            AppLogger.i(TAG, "start -> running=$ok")
            ok
        }.getOrElse {
            AppLogger.e(TAG, "start 异常: " + it.message)
            false
        }
    }

    fun stop(context: Context) {
        runCatching {
            ScriptIo.remove(flag)
            val pid = ScriptIo.exec("cat $lockFile 2>/dev/null")?.trim()?.toIntOrNull()
            pid?.let { ScriptIo.killPid(it) }
            ScriptIo.killByPath(script)
            ScriptIo.remove(lockFile)
            ScriptIo.remove(pidFile)
        }
    }

    fun readLog(maxLines: Int = 80): String = ScriptIo.readFile(log, maxLines)
}
