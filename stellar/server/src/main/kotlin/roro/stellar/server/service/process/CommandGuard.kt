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

import android.content.ComponentName
import android.content.Intent
import rikka.hidden.compat.ActivityManagerApis
import roro.stellar.server.ServerConstants
import roro.stellar.server.util.Logger
import java.io.File
import java.util.concurrent.atomic.AtomicLong

object CommandGuard {

    private val LOGGER = Logger("CommandGuard")

    private val DIR: File = File("/data/local/tmp/stellar_guard")
    private val DEBUG_LOG: File = File(DIR, "launch_debug.log")
    private const val DEBUG_LOG_MAX = 512 * 1024L

    private const val CONFIRM_TIMEOUT_MS = 30_000L
    private const val POLL_INTERVAL_MS = 150L
    private const val MAX_CMD_LEN = 4000

    /** 显式拉起的目标 Activity（管理器 App 内） */
    private const val GUARD_ACTIVITY = "dev.stellar.hijack.CommandGuardActivity"

    private val SEQ = AtomicLong(0)

    const val KIND_ALERT = "block"
    const val KIND_CONFIRM = "confirm"

    const val REPLY_ALLOW = "ALLOW"
    const val REPLY_DENY = "DENY"
    const val REPLY_ACK = "ACKNOWLEDGED"
    const val REPLY_BLOCK_SILENT = "BLOCK_SILENT"

    internal fun debug(msg: String) {
        try {
            if (!DIR.exists()) DIR.mkdirs()
            if (DEBUG_LOG.exists() && DEBUG_LOG.length() > DEBUG_LOG_MAX) {
                val bak = File(DIR, "launch_debug.log.bak")
                runCatching { bak.delete() }
                runCatching { DEBUG_LOG.renameTo(bak) }
            }
            val thread = Thread.currentThread().name
            val stack = Throwable().stackTrace
                .firstOrNull {
                    it.className.contains("stellar") && !it.className.contains("CommandGuard")
                }
                ?.let {
                    " at ${it.className.substringAfterLast('.')}.${it.methodName}(${it.fileName}:${it.lineNumber})"
                }
                ?: ""
            DEBUG_LOG.appendText("[${System.currentTimeMillis()}] [$thread] $msg$stack\n")
        } catch (_: Throwable) {
        }
    }

    fun showBlockedAlert(
        packageName: String?,
        command: String,
        reason: String,
        userId: Int,
        riskKind: String = "critical",
        riskLevel: String = "critical",
        analysis: String = ""
    ) {
        debug("showBlockedAlert: pkg=$packageName, userId=$userId, reason=$reason")
        val id = nextId()
        val request = writeRequest(
            id, KIND_ALERT, packageName, command, reason, riskKind, riskLevel, analysis
        )
        if (request == null) {
            debug("showBlockedAlert: writeRequest FAILED")
            LOGGER.w("告警框请求文件写入失败")
            return
        }
        val ok = launch(
            id, KIND_ALERT, packageName, command, reason, request,
            userId, riskKind, riskLevel, analysis
        )
        debug("showBlockedAlert: launch result=$ok")
        if (!ok) {
            cleanup(id)
            return
        }

        // ★ 轮询 .resp，拿到 BLOCK_SILENT 就记静默拦截
        Thread {
            val respFile = File(DIR, "$id.resp")
            val deadline = System.currentTimeMillis() + 10_000L
            while (System.currentTimeMillis() < deadline) {
                if (respFile.isFile) {
                    val text = runCatching { respFile.readText() }
                        .getOrDefault("")
                        .trim()
                        .uppercase()
                    if (text == REPLY_BLOCK_SILENT) {
                        CommandAlwaysAllow.addDeny(packageName, command)
                        debug("showBlockedAlert: 已记录静默拦截 pkg=$packageName, cmd=$command")
                    }
                    if (text.isNotEmpty()) break
                }
                try {
                    Thread.sleep(POLL_INTERVAL_MS)
                } catch (_: InterruptedException) {
                    break
                }
            }
            cleanup(id)
        }.apply { isDaemon = true }.start()
    }

    fun askForConfirmation(
        packageName: String?,
        command: String,
        reason: String,
        userId: Int,
        riskKind: String = "normal",
        riskLevel: String = "high",
        analysis: String = ""
    ): String {
        debug("askForConfirmation START: pkg=$packageName, userId=$userId, reason=$reason")
        val id = nextId()
        debug("askForConfirmation: id=$id")

        val request = writeRequest(
            id, KIND_CONFIRM, packageName, command, reason, riskKind, riskLevel, analysis
        )
        if (request == null) {
            debug("askForConfirmation: writeRequest FAILED → DENY")
            return REPLY_DENY
        }

        val launched = launch(
            id, KIND_CONFIRM, packageName, command, reason, request,
            userId, riskKind, riskLevel, analysis
        )
        debug("askForConfirmation: launch result=$launched")
        if (!launched) {
            debug("askForConfirmation: launch FAILED → DENY")
            cleanup(id)
            return REPLY_DENY
        }

        val respFile = File(DIR, "$id.resp")
        val deadline = System.currentTimeMillis() + CONFIRM_TIMEOUT_MS
        var polls = 0
        while (System.currentTimeMillis() < deadline) {
            try {
                if (respFile.isFile) {
                    val text = runCatching { respFile.readText() }
                        .getOrDefault("")
                        .trim()
                        .uppercase()
                    if (text.isNotEmpty()) {
                        debug("askForConfirmation: got reply '$text' from ${respFile.absolutePath}")
                        cleanup(id)
                        return text
                    }
                }
                polls++
                if (polls % 20 == 0) {
                    debug(
                        "askForConfirmation: poll #$polls, " +
                                "respExists=${respFile.exists()}, " +
                                "reqExists=${File(DIR, "$id.req").exists()}"
                    )
                }
                Thread.sleep(POLL_INTERVAL_MS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                debug("askForConfirmation: interrupted → DENY")
                cleanup(id)
                return REPLY_DENY
            }
        }
        debug("askForConfirmation: 用户决策超时 → DENY")
        cleanup(id)
        return REPLY_DENY
    }

    private fun nextId(): Long =
        "${System.currentTimeMillis()}${SEQ.incrementAndGet()}".toLong()

    private fun writeRequest(
        id: Long,
        kind: String,
        packageName: String?,
        command: String,
        reason: String,
        riskKind: String,
        riskLevel: String = "high",
        analysis: String = ""
    ): String? {
        return try {
            if (!DIR.exists() && !DIR.mkdirs()) {
                debug("writeRequest: cannot create DIR")
                return null
            }
            runCatching {
                Runtime.getRuntime().exec(arrayOf("chmod", "0777", DIR.absolutePath)).waitFor()
            }

            val req = File(DIR, "$id.req")
            val body = buildString {
                append("id=").append(id).append('\n')
                append("kind=").append(kind).append('\n')
                append("package=").append(packageName ?: "").append('\n')
                append("reason=").append(reason.replace('\n', ' ')).append('\n')
                append("riskKind=").append(riskKind).append('\n')
                append("riskLevel=").append(riskLevel).append('\n')
                append("analysis=").append(analysis.replace('\n', ' ')).append('\n')
                append("command=")
                    .append(command.take(MAX_CMD_LEN).replace('\n', ' ').replace('\r', ' '))
                    .append('\n')
            }
            req.writeText(body)
            runCatching {
                Runtime.getRuntime().exec(arrayOf("chmod", "0666", req.absolutePath)).waitFor()
            }

            // ★ 预创建 .resp 并放开权限，供 App 直接写入决策结果
            val resp = File(DIR, "$id.resp")
            runCatching { resp.delete() }
            runCatching { resp.writeText("") }
            runCatching {
                Runtime.getRuntime().exec(arrayOf("chmod", "0666", resp.absolutePath)).waitFor()
            }

            debug("writeRequest OK: ${req.absolutePath}")
            req.absolutePath
        } catch (t: Throwable) {
            debug("writeRequest exception: ${t.javaClass.name}: ${t.message}")
            null
        }
    }

    private fun launch(
        id: Long,
        kind: String,
        packageName: String?,
        command: String,
        reason: String,
        requestPath: String,
        userId: Int,
        riskKind: String,
        riskLevel: String = "high",
        analysis: String = ""
    ): Boolean {
        return try {
            val targetPkg = ServerConstants.MANAGER_APPLICATION_ID
            val component = ComponentName(targetPkg, GUARD_ACTIVITY)
            debug("launch: component=$component, userId=$userId")

            val intent = Intent().apply {
                this.component = component
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
                putExtra("id", id)
                putExtra("kind", kind)
                putExtra("packageName", packageName)
                putExtra("command", command.take(MAX_CMD_LEN))
                putExtra("reason", reason)
                putExtra("requestPath", requestPath)
                putExtra("riskKind", riskKind)
                putExtra("riskLevel", riskLevel)
                putExtra("analysis", analysis)
            }

            debug("launch: intent=$intent")
            ActivityManagerApis.startActivityNoThrow(intent, null, userId)
            debug("launch: startActivityNoThrow 正常返回")
            true
        } catch (t: Throwable) {
            val stack = t.stackTraceToString()
            debug("launch: EXCEPTION ${t.javaClass.name}: ${t.message}\n$stack")
            try {
                File(DIR, "launch_error.txt").writeText(
                    "time=${System.currentTimeMillis()}\n" +
                            "component=${ServerConstants.MANAGER_APPLICATION_ID}/$GUARD_ACTIVITY\n" +
                            "userId=$userId\n" +
                            "exception=${t.javaClass.name}: ${t.message}\n\n" +
                            stack
                )
            } catch (_: Throwable) {
            }
            LOGGER.w(t, "拉起命令拦截对话框失败")
            false
        }
    }

    private fun cleanup(id: Long) {
        runCatching { File(DIR, "$id.req").delete() }
        runCatching { File(DIR, "$id.resp").delete() }
    }

    fun handshakeDirPath(): String = DIR.absolutePath
}