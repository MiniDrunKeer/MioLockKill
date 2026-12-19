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
package roro.stellar.server.service.process.policy

import roro.stellar.server.service.process.CommandAlwaysAllow
import roro.stellar.server.service.process.CommandGuard
import roro.stellar.server.util.Logger
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class StdinGateway(
    private val callerPackage: String?,
    private val userId: Int,
    private val realStdin: OutputStream
) : Thread("StdinGateway") {

    private val LOGGER = Logger("StdinGateway")
    private val queue = LinkedBlockingQueue<Any>(256)
    @Volatile private var stopped = false
    private var realClosed = false

    companion object {
        private const val COALESCE_MS = 180L
        private const val MAX_SCRIPT = 64 * 1024
        private val EOF = Any()
    }

    fun push(bytes: ByteArray) {
        if (!stopped) queue.offer(bytes)
    }

    fun end() {
        stopped = true
        queue.offer(EOF)
    }

    override fun run() {
        val buffer = ByteArrayOutputStream()
        try {
            while (!stopped) {
                val item = queue.poll(COALESCE_MS, TimeUnit.MILLISECONDS) ?: continue
                if (item === EOF) {
                    if (buffer.size() > 0 && !flush(buffer.toByteArray())) return
                    closeReal()
                    return
                }
                buffer.write(item as ByteArray)

                var eof = false
                while (!stopped) {
                    val next = queue.poll(COALESCE_MS, TimeUnit.MILLISECONDS) ?: break
                    if (next === EOF) { eof = true; break }
                    buffer.write(next as ByteArray)
                    if (buffer.size() >= MAX_SCRIPT) break
                }
                if (eof) {
                    if (buffer.size() > 0 && !flush(buffer.toByteArray())) return
                    closeReal()
                    return
                }

                val text = buffer.toString("UTF-8")
                val lastNewline = text.lastIndexOf('\n')
                if (lastNewline < 0) {
                    if (buffer.size() > MAX_SCRIPT) {
                        blockTooLarge()
                        return
                    }
                    continue
                }

                val complete = text.substring(0, lastNewline + 1)
                val rest = text.substring(lastNewline + 1)
                buffer.reset()
                if (rest.isNotEmpty()) buffer.write(rest.toByteArray(Charsets.UTF_8))

                if (!flush(complete.toByteArray(Charsets.UTF_8))) return
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (t: Throwable) {
            LOGGER.w(t, "stdin 网关异常")
        } finally {
            closeReal()
        }
    }

    private fun flush(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val text = String(bytes, Charsets.UTF_8)
        if (text.isBlank()) return writeReal(bytes)
        val trimmed = text.trim()

        // ★ 命中「以后不显示」记录：直接静默拦截，不弹窗
        if (CommandAlwaysAllow.containsDeny(callerPackage, trimmed)) {
            LOGGER.i("命中静默拦截记录，直接拒绝: %s", trimmed)
            closeReal()
            return false
        }

        // ★ 命中「始终允许」记录：直接放行
        if (CommandAlwaysAllow.contains(callerPackage, trimmed)) {
            return writeReal(bytes)
        }

        val decision = PolicyEngine.evaluate(callerPackage, text)
        if (decision.action == PolicyAction.BLOCK) {
            LOGGER.e("拦截 stdin 危险命令: ${decision.reason}")
            blockAndAlert(decision.reason, trimmed)
            return false
        }
        return writeReal(bytes)
    }

    private fun blockAndAlert(reason: String, command: String) {
        CommandGuard.showBlockedAlert(callerPackage, command, reason, userId)
        closeReal()
    }

    private fun blockTooLarge() {
        blockAndAlert("脚本超过大小限制，无法完整审计", "(脚本过大)")
    }

    private fun writeReal(bytes: ByteArray): Boolean {
        return try {
            realStdin.write(bytes)
            realStdin.flush()
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun closeReal() {
        if (realClosed) return
        realClosed = true
        runCatching { realStdin.close() }
    }
}