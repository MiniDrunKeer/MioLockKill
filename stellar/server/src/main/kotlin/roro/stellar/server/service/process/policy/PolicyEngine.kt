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

import roro.stellar.server.ServerConstants
import roro.stellar.server.service.process.CommandWhitelist

enum class PolicyAction { ALLOW, BLOCK }

data class PolicyDecision(
    val action: PolicyAction,
    val reason: String,
    val score: Int = 0
)

object PolicyEngine {
    fun evaluate(callerPackage: String?, script: String): PolicyDecision {
        if (callerPackage == ServerConstants.MANAGER_APPLICATION_ID) {
            return PolicyDecision(PolicyAction.ALLOW, "管理器自身")
        }
        if (CommandWhitelist.contains(callerPackage)) {
            return PolicyDecision(PolicyAction.ALLOW, "白名单应用")
        }

        val facts = ShellScriptAnalyzer.analyze(script)
        if (facts.truncated) {
            return PolicyDecision(PolicyAction.BLOCK, "脚本超过 64KB，无法完整审计", 100)
        }
        if (facts.protectedTargets.isNotEmpty()) {
            return PolicyDecision(PolicyAction.BLOCK, "试图破坏系统关键组件：${facts.protectedTargets.joinToString()}", facts.score)
        }
        if (facts.score >= 60) {
            val cmds = facts.dangerousCommands.joinToString("、").ifEmpty { "未知高危操作" }
            return PolicyDecision(PolicyAction.BLOCK, "行为链评分 ${facts.score}，检测到危险操作：$cmds", facts.score)
        }
        if (facts.encodedOrDynamic) {
            return PolicyDecision(PolicyAction.BLOCK, "检测到编码/动态执行，无法审计真实内容", facts.score)
        }

        return PolicyDecision(PolicyAction.ALLOW, "未发现危险行为", facts.score)
    }
}
