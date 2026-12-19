// ===========================================================================
// 来源：游龙安全护盾（YouLong Security Shield）
//   https://github.com/iill392/youlong-security
//   应用包名：com.youlong.hd、com.youlong.tool
//   上游 Stellar 无此模块，系游龙 2026-10-31 新增的自研拦截/策略模块
//
// 本文件为游龙自研代码，按 AGPL-3.0 授权（Copyright (C) 2026 游龙）。
// 完整许可文本见本仓库 LICENSES/AGPL-3.0.txt。
//
// 修改说明（MioLockKill）：
//   - 移植自游龙安全护盾内嵌 Stellar 服务端的拦截/策略模块
//   - 对应游龙版本：9.9.x（该版本缺少后续新增的检测逻辑）
//   - MioLockKill 对原文件仅做包名适配（mio.lock.kill）与少量路径调整
//   - 本仓库未对本案做逐行重构，保留原实现
// ===========================================================================
package roro.stellar.server.service.process

import roro.stellar.server.util.Logger
import java.io.File

object CommandAlwaysAllow {

    private val LOGGER = Logger("CommandAlwaysAllow")

    private val DIR = File("/data/local/tmp/stellar_guard")

    /** 「始终允许」记录 */
    private val FILE = File(DIR, "command_always_allow.txt")

    /** 「以后不显示」（静默拦截）记录 */
    private val DENY_FILE = File(DIR, "command_always_deny.txt")

    private const val MAX_ENTRIES = 300
    private const val MAX_COMMAND_LEN = 4096

    private val lock = Any()

    @Volatile
    private var entries: List<Entry>? = null
    @Volatile
    private var loadedMtime = -1L

    @Volatile
    private var denyEntries: List<Entry>? = null
    @Volatile
    private var denyMtime = -1L

    private data class Entry(val pkg: String, val command: String)

    // ───────────────────────── 始终允许 ─────────────────────────

    fun contains(callerPackage: String?, command: String?): Boolean {
        if (callerPackage.isNullOrEmpty() || command.isNullOrBlank()) return false
        val key = normalize(command)
        if (key.isEmpty()) return false
        return snapshot().any { it.pkg == callerPackage && it.command == key }
    }

    fun add(callerPackage: String?, command: String?) {
        if (callerPackage.isNullOrEmpty() || command.isNullOrBlank()) return
        val pkg = callerPackage
        val key = normalize(command)
        if (key.isEmpty()) return
        if (key.length > MAX_COMMAND_LEN) {
            LOGGER.w("命令过长（%d），不记录「始终允许」", key.length)
            return
        }
        synchronized(lock) {
            val list = ArrayList(snapshot())
            if (list.any { it.pkg == pkg && it.command == key }) return
            list.add(Entry(pkg, key))
            while (list.size > MAX_ENTRIES) list.removeAt(0)
            persist(list)
        }
    }

    private fun snapshot(): List<Entry> {
        synchronized(lock) {
            val mtime = if (FILE.isFile) FILE.lastModified() else 0L
            val cached = entries
            if (cached != null && mtime == loadedMtime) return cached
            val list = readEntries(FILE, mtime)
            entries = list
            loadedMtime = mtime
            return list
        }
    }

    private fun persist(list: List<Entry>) {
        writeEntries(FILE, list)
        entries = list
        loadedMtime = FILE.lastModified()
        LOGGER.i("「始终允许」记录已保存，共 %d 条", list.size)
    }

    // ───────────────────────── 以后不显示（静默拦截）─────────────────────────

    fun containsDeny(callerPackage: String?, command: String?): Boolean {
        if (callerPackage.isNullOrEmpty() || command.isNullOrBlank()) return false
        val key = normalize(command)
        if (key.isEmpty()) return false
        return snapshotDeny().any { it.pkg == callerPackage && it.command == key }
    }

    fun addDeny(callerPackage: String?, command: String?) {
        if (callerPackage.isNullOrEmpty() || command.isNullOrBlank()) return
        val pkg = callerPackage
        val key = normalize(command)
        if (key.isEmpty()) return
        if (key.length > MAX_COMMAND_LEN) {
            LOGGER.w("命令过长（%d），不记录「静默拦截」", key.length)
            return
        }
        synchronized(lock) {
            val list = ArrayList(snapshotDeny())
            if (list.any { it.pkg == pkg && it.command == key }) return
            list.add(Entry(pkg, key))
            while (list.size > MAX_ENTRIES) list.removeAt(0)
            persistDeny(list)
        }
    }

    private fun snapshotDeny(): List<Entry> {
        synchronized(lock) {
            val mtime = if (DENY_FILE.isFile) DENY_FILE.lastModified() else 0L
            val cached = denyEntries
            if (cached != null && mtime == denyMtime) return cached
            val list = readEntries(DENY_FILE, mtime)
            denyEntries = list
            denyMtime = mtime
            return list
        }
    }

    private fun persistDeny(list: List<Entry>) {
        writeEntries(DENY_FILE, list)
        denyEntries = list
        denyMtime = DENY_FILE.lastModified()
        LOGGER.i("「静默拦截」记录已保存，共 %d 条", list.size)
    }

    // ───────────────────────── 通用读写 ─────────────────────────

    private fun readEntries(file: File, mtime: Long): List<Entry> {
        val list = ArrayList<Entry>()
        if (mtime <= 0L) return list
        try {
            file.readLines().forEach { line ->
                val idx = line.indexOf('\t')
                if (idx > 0) {
                    val pkg = line.substring(0, idx).trim()
                    val cmd = line.substring(idx + 1).trim()
                    if (pkg.isNotEmpty() && cmd.isNotEmpty()) list.add(Entry(pkg, cmd))
                }
            }
        } catch (t: Throwable) {
            LOGGER.w(t, "读取记录失败: %s", file.name)
        }
        return list
    }

    private fun writeEntries(file: File, list: List<Entry>) {
        try {
            if (!DIR.exists() && !DIR.mkdirs()) {
                LOGGER.w("无法创建握手目录 %s", DIR.absolutePath)
                return
            }
            val body = buildString {
                list.forEach { append(it.pkg).append('\t').append(it.command).append('\n') }
            }
            val tmp = File(DIR, "${file.name}.tmp")
            tmp.writeText(body)
            file.delete()
            if (!tmp.renameTo(file)) {
                LOGGER.w("重命名记录文件失败: %s", file.name)
                return
            }
            runCatching {
                Runtime.getRuntime()
                    .exec(arrayOf("chmod", "0600", file.absolutePath))
                    .waitFor()
            }
        } catch (t: Throwable) {
            LOGGER.w(t, "写入记录失败: %s", file.name)
        }
    }

    private fun normalize(command: String): String =
        command
            .replace('\t', ' ')
            .replace('\r', ' ')
            .replace('\n', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
}