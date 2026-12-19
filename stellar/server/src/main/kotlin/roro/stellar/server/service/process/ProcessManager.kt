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

import com.stellar.server.IRemoteProcess
import com.stellar.server.IRemotePtyProcess
import rikka.hidden.compat.PackageManagerApis
import rikka.rish.RishConfig
import rikka.rish.RishConstants
import rikka.rish.RishHost
import roro.stellar.server.ConfigManager
import roro.stellar.server.ServerConstants.MANAGER_APPLICATION_ID
import roro.stellar.server.bootstrap.ServerBootstrap
import roro.stellar.server.ClientManager
import roro.stellar.server.api.RemoteProcessHolder
import roro.stellar.server.api.RemotePtyProcessHolder
import roro.stellar.server.shizuku.ShizukuApiConstants
import roro.stellar.server.util.Logger
import java.io.File
import java.io.IOException

class ProcessManager(private val clientManager: ClientManager) {

    companion object {
        private val LOGGER = Logger("ProcessManager")
        private const val PER_USER_RANGE = 100000
    }

    fun newProcess(
        uid: Int,
        pid: Int,
        cmd: Array<String?>,
        env: Array<String?>?,
        dir: String?
    ): IRemoteProcess {
        LOGGER.d("newProcess: uid=$uid, cmd=${cmd.contentToString()}, dir=$dir")
        guard(uid, pid, cmd)

        val callerPackage = resolvePackageName(uid)
        val isManager = callerPackage == MANAGER_APPLICATION_ID
        val riskEnabled = clientManager.configManager
            .getPermissionFlag(uid, "risk_intercept") == ConfigManager.FLAG_GRANTED

        val process: Process = try {
            Runtime.getRuntime().exec(cmd, env, if (dir != null) File(dir) else null)
        } catch (e: IOException) {
            throw IllegalStateException(e.message)
        }

        val clientRecord = clientManager.findClient(uid, pid)
        val token = clientRecord?.client?.asBinder()
        return RemoteProcessHolder(process, token, callerPackage, uid, isManager, riskEnabled, clientManager)
    }

    fun newPtyProcess(
        uid: Int,
        pid: Int,
        cmd: Array<String?>,
        env: Array<String?>?,
        dir: String?
    ): IRemotePtyProcess {
        LOGGER.d("newPtyProcess: uid=$uid, cmd=${cmd.contentToString()}, dir=$dir")
        // ★ 只保留 guard()，它已经覆盖启动参数拦截；不再重复调 PolicyEngine
        guard(uid, pid, cmd)

        ServerBootstrap.managerApplicationInfo?.nativeLibraryDir?.let {
            RishConfig.setLibraryPath(it)
        }
        RishConfig.init(ShizukuApiConstants.BINDER_DESCRIPTOR, 30000)
        val tty = (RishConstants.ATTY_IN or RishConstants.ATTY_OUT or RishConstants.ATTY_ERR).toByte()
        val host = RishHost(
            cmd.filterNotNull().toTypedArray(),
            env?.filterNotNull()?.toTypedArray(),
            dir ?: "",
            tty,
            null, null, null
        )
        host.start()
        val token = clientManager.findClient(uid, pid)?.client?.asBinder()
        return RemotePtyProcessHolder(host, token)
    }

    private fun guard(uid: Int, pid: Int, cmd: Array<String?>) {
        CommandGuard.debug("guard() ENTER: uid=$uid, pid=$pid, cmd=${cmd.contentToString()}")

        val callerPackage = resolvePackageName(uid)
        val isManager = callerPackage == MANAGER_APPLICATION_ID

        if (isManager) {
            CommandGuard.debug("guard() isManager=true，放行")
            return
        }

        // ★ 启动参数只做硬拦截，不做 NeedConfirm；交互式命令交给 StdinGateway
        val flat = cmd.filterNotNull().joinToString(" ")
        if (flat.isBlank()) return

        // 命中「以后不显示」直接拒绝
        if (CommandAlwaysAllow.containsDeny(callerPackage, flat)) {
            CommandGuard.debug("guard() 命中静默拦截记录，直接拒绝")
            throw SecurityException("该命令已被用户设为静默拦截")
        }

        // 命中「始终允许」直接放行
        if (CommandAlwaysAllow.contains(callerPackage, flat)) {
            CommandGuard.debug("guard() 命中始终允许记录，放行")
            return
        }

        val decision = CommandInterceptor.inspect(
            cmd = cmd,
            callerPackage = callerPackage,
            isManager = isManager,
            riskEnabled = clientManager.configManager
                .getPermissionFlag(uid, "risk_intercept") == ConfigManager.FLAG_GRANTED,
            isAlwaysAllow = false
        )

        CommandGuard.debug("guard() decision=$decision")
        val userId = uid / PER_USER_RANGE

        when (decision) {
            is InterceptDecision.Allow -> {
                CommandGuard.debug("guard() → ALLOW")
                return
            }

            is InterceptDecision.Block -> {
                CommandGuard.debug("guard() → BLOCK: ${decision.reason}")
                CommandGuard.showBlockedAlert(
                    callerPackage, flat, decision.reason, userId,
                    decision.riskKind, decision.riskLevel, decision.analysis
                )
                throw SecurityException("命令已被拦截：${decision.reason}")
            }

            is InterceptDecision.NeedConfirm -> {
                CommandGuard.debug("guard() → NEED_CONFIRM: ${decision.reason}")
                val result = CommandGuard.askForConfirmation(
                    callerPackage, flat, decision.reason, userId,
                    decision.riskKind, decision.riskLevel, decision.analysis
                )
                CommandGuard.debug("guard() ← 用户答复: $result")

                when {
                    result == "ALLOW_REMEMBER" -> {
                        // ★ 只记这条命令，不写 shell_allow
                        CommandAlwaysAllow.add(callerPackage, flat)
                    }
                    result.startsWith("ALLOW") -> {
                        // 单次放行
                    }
                    result == "DENY_REMEMBER" -> {
                        // ★ 只记这条命令，不写 shell_allow=DENIED
                        CommandAlwaysAllow.addDeny(callerPackage, flat)
                        throw SecurityException("命令已被用户拒绝：${decision.reason}")
                    }
                    else -> throw SecurityException("命令已被用户拒绝：${decision.reason}")
                }
            }
        }
    }

    private fun resolvePackageName(uid: Int): String? {
        clientManager.findClients(uid).firstOrNull()?.packageName?.let { return it }
        return runCatching {
            PackageManagerApis.getPackagesForUidNoThrow(uid)?.firstOrNull()
        }.getOrNull()
    }
}