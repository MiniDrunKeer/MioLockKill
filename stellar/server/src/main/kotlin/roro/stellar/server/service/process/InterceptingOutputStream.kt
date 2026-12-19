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

import roro.stellar.server.ClientManager
import roro.stellar.server.ConfigManager
import roro.stellar.server.util.Logger
import java.io.FilterOutputStream
import java.io.OutputStream

class InterceptingOutputStream(
    out: OutputStream,
    private val callerPackage: String?,
    private val callerUid: Int,
    private val isManager: Boolean,
    private val riskEnabled: Boolean,
    private val clientManager: ClientManager,
) : FilterOutputStream(out) {

    companion object {
        private val LOGGER = Logger("InterceptingOutputStream")
    }

    private val buffer = StringBuilder()
    private val flushLock = Any()
    private var closed = false

    override fun write(b: Int) {
        if (closed) return
        if (b == '\n'.code) flushLine() else buffer.append(b.toChar())
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        if (closed) return
        var start = off
        val end = off + len
        for (i in off until end) {
            if (b[i] == '\n'.code.toByte()) {
                for (j in start until i) buffer.append(b[j].toInt().and(0xFF).toChar())
                flushLine()
                start = i + 1
            }
        }
        for (j in start until end) buffer.append(b[j].toInt().and(0xFF).toChar())
    }

    private fun flushLine() {
        synchronized(flushLock) {
            val line = buffer.toString().trim()
            buffer.setLength(0)
            if (line.isEmpty()) return

            val currentFlag = clientManager.configManager
                .getPermissionFlag(callerUid, "shell_allow")

            CommandGuard.debug(
                "IOS.flushLine: uid=$callerUid, pkg=$callerPackage, " +
                        "shell_allow=$currentFlag, line=$line"
            )

            if (currentFlag == ConfigManager.FLAG_GRANTED) {
                runCatching { out.write(line.toByteArray()); out.write('\n'.code) }
                return
            }

            if (currentFlag == ConfigManager.FLAG_DENIED) {
                LOGGER.i("shell_allow=DENIED，拒绝所有命令: pkg=%s, line=%s", callerPackage, line)
                closed = true
                runCatching { out.close() }
                return
            }

            val cmd: Array<String?> = line.split(Regex("\\s+"))
                .map { it as String? }
                .toTypedArray()

            val decision = CommandInterceptor.inspect(
                cmd = cmd,
                callerPackage = callerPackage,
                isManager = isManager,
                riskEnabled = riskEnabled,
                isAlwaysAllow = false
            )

            when (decision) {
                is InterceptDecision.Allow -> {
                    runCatching { out.write(line.toByteArray()); out.write('\n'.code) }
                }

                is InterceptDecision.Block -> {
                    CommandGuard.showBlockedAlert(
                        callerPackage, line, decision.reason, callerUid / 100000,
                        decision.riskKind, decision.riskLevel, decision.analysis
                    )
                    return // 已拦截，跳过本行，不再走 Confirm
                }

                is InterceptDecision.NeedConfirm -> {
                    val result = CommandGuard.askForConfirmation(
                        callerPackage, line, decision.reason, callerUid / 100000,
                        decision.riskKind, decision.riskLevel, decision.analysis
                    )

                    CommandGuard.debug(
                        "IOS.askForConfirmation 返回: result=$result, " +
                                "uid=$callerUid, line=$line"
                    )

                    when {
                        result == "ALLOW_REMEMBER" -> {
                            clientManager.configManager.updatePermission(
                                callerUid, "shell_allow", ConfigManager.FLAG_GRANTED
                            )
                            CommandGuard.debug(
                                "IOS: 写入 ALLOW_REMEMBER 后读回 shell_allow=" +
                                        clientManager.configManager.getPermissionFlag(callerUid, "shell_allow")
                            )
                            runCatching { out.write(line.toByteArray()); out.write('\n'.code) }
                        }

                        result.startsWith("ALLOW") -> {
                            runCatching { out.write(line.toByteArray()); out.write('\n'.code) }
                        }

                        result == "DENY_REMEMBER" -> {
                            clientManager.configManager.updatePermission(
                                callerUid, "shell_allow", ConfigManager.FLAG_DENIED
                            )
                            CommandGuard.debug(
                                "IOS: 写入 DENY_REMEMBER 后读回 shell_allow=" +
                                        clientManager.configManager.getPermissionFlag(callerUid, "shell_allow")
                            )
                            closed = true
                            runCatching { out.close() }
                        }

                        else -> {
                            // 单次拒绝：不写回 out，不关流
                        }
                    }
                }
            }
        }
    }

    override fun flush() {
        if (!closed && buffer.isNotEmpty()) runCatching { flushLine() }
        if (!closed) runCatching { out.flush() }
    }

    override fun close() {
        if (!closed && buffer.isNotEmpty()) runCatching { flushLine() }
        closed = true
        runCatching { super.close() }
    }
}