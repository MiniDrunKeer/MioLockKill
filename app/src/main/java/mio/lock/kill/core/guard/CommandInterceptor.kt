package mio.lock.kill.core.guard

import android.content.Context
import android.util.Log

/**
 * 命令拦截运行时。
 *
 * 把 [InterceptConfig] 的判定结果落到实际调用链上：
 *  - 所有经由本应用代发的 Shell 命令都先过 [check]
 *  - 被拦截的命令不执行，立刻给出原因并记录事件
 */
object CommandInterceptor {

    private const val TAG = "CommandInterceptor"

    /** 拦截判定结果 */
    data class Decision(
        val blocked: Boolean,
        val reason: String? = null,
        val category: InterceptConfig.Category? = null,
        val target: String? = null
    ) {
        companion object {
            val ALLOW = Decision(false)
        }
    }

    /**
     * 判定一条命令是否应当拦截。
     *
     * @param callerPackage 发起方包名
     * @param command 命令原文
     */
    fun check(context: Context, callerPackage: String, command: String): Decision {
        if (command.isBlank()) return Decision.ALLOW

        val reason = InterceptConfig.shouldBlock(context, callerPackage, command)
            ?: return Decision.ALLOW

        val category = InterceptConfig.classify(command)
        val target = InterceptConfig.extractTargetPackage(command)
        Log.w(
            TAG,
            "BLOCK caller=" + callerPackage + " cat=" + (category?.id ?: "-") +
                " target=" + (target ?: "-") + " cmd=" + command.take(100)
        )
        return Decision(true, reason, category, target)
    }

    /**
     * 拦截后的事件上报：写入事件总线，供 UI 与通知消费。
     */
    fun notifyBlocked(context: Context, callerPackage: String, decision: Decision, command: String) {
        val event = GuardEvent(
            target = callerPackage,
            state = decision.category?.label ?: "命令拦截",
            action = "blocked",
            timestamp = System.currentTimeMillis()
        )
        GuardEventBus.publish(event)
        runCatching { GuardNotifier.notifyEvent(context, event) }
            .onFailure { Log.e(TAG, "notifyBlocked 失败", it) }
        Log.w(TAG, "命令已拦截: " + (decision.reason ?: "") + " / " + command.take(120))
    }

    /**
     * 带拦截判定的执行入口。
     *
     * @param executor 真正执行命令的函数
     * @return null 表示被拦截未执行；否则返回执行输出
     */
    fun runGuarded(
        context: Context,
        callerPackage: String,
        command: String,
        executor: (String) -> String?
    ): String? {
        val decision = check(context, callerPackage, command)
        if (decision.blocked) {
            notifyBlocked(context, callerPackage, decision, command)
            return null
        }
        return executor(command)
    }
}
