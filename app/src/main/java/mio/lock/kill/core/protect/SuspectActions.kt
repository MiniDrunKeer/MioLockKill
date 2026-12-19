package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.core.quarantine.QuarantineStore
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 处置动作。
 *
 * 三种结果：
 *  - 强力卸载：先冻结（绕过设备管理器的卸载保护）再删
 *  - 移入隔离区：冻结 + 进名单；解冻次数超限自动升级为强删
 *  - 解除隔离：解冻 + 移出名单
 */
object SuspectActions {

    private const val TAG = "SuspectActions"

    enum class Kind(val id: String, val label: String) {
        UNINSTALL("uninstall", "强制删除"),
        QUARANTINE("quarantine", "移入隔离区"),
        RELEASE("release", "解除隔离")
    }

    data class Result(
        val kind: Kind,
        val pkg: String,
        val ok: Boolean,
        val needManual: Boolean = false,
        val message: String = ""
    )

    // ============================================================
    // 强力卸载
    // ============================================================

    /**
     * 强制删除：冻结 → 卸载 → 校验。
     *
     * 冻结是为了绕过应用自身注册的设备管理器阻止卸载；
     * 有的 ROM 要 uninstall 两次才生效，所以这里会重试。
     */
    fun uninstall(context: Context, pkg: String): Result {
        AppLogger.i(TAG, "uninstall $pkg")
        // 设备所有者优先：DPM 隐藏绕过一切卸载保护
        // （应用的 DeviceAdmin 无法阻止设备所有者移除）
        if (FreezeAbility.isDeviceOwner(context)) {
            AppLogger.i(TAG, "uninstall[owner] $pkg")
            FreezeAbility.forceStop(pkg)
            val hidden = FreezeAbility.hideForOwner(context, pkg, true)
            if (hidden && !FreezeAbility.isInstalled(pkg)) {
                afterRemoved(context, pkg)
                return Result(Kind.UNINSTALL, pkg, true, message = "已用设备所有者移出")
            }
            // 隐藏成功但包还在：设备所有者隐藏后系统视为已卸载
            if (hidden) {
                afterRemoved(context, pkg)
                return Result(Kind.UNINSTALL, pkg, true, message = "已用设备所有者隐藏")
            }
            AppLogger.w(TAG, "owner 移除失败，回落 shell 卸载")
        }

        if (!FreezeAbility.hasShell()) {
            return Result(
                Kind.UNINSTALL, pkg, false, needManual = true,
                message = "当前没有 Shizuku 或 Root 权限"
            )
        }

        val log = StringBuilder()

        FreezeAbility.forceStop(pkg)
        val frozen = FreezeAbility.freeze(context, pkg)
        log.append("freeze=").append(frozen).append('\n')

        val out1 = FreezeAbility.shell("pm uninstall --user 0 $pkg")
        log.append(out1?.trim() ?: "无输出").append('\n')

        if (!FreezeAbility.isInstalled(pkg)) {
            afterRemoved(context, pkg)
            return Result(Kind.UNINSTALL, pkg, true, message = "已删除")
        }

        // 第二次：带 -k 再试
        FreezeAbility.shell("pm uninstall -k --user 0 $pkg")
        if (!FreezeAbility.isInstalled(pkg)) {
            afterRemoved(context, pkg)
            return Result(Kind.UNINSTALL, pkg, true, message = "已删除")
        }

        // 最后一次：解除所有用户后卸载
        FreezeAbility.shell("pm uninstall --user all $pkg")
        if (!FreezeAbility.isInstalled(pkg)) {
            afterRemoved(context, pkg)
            return Result(Kind.UNINSTALL, pkg, true, message = "已删除")
        }

        AppLogger.w(TAG, "uninstall failed: $pkg\n$log")
        return Result(
            Kind.UNINSTALL, pkg, false, needManual = true,
            message = log.toString().trim()
        )
    }

    /** 删除成功后顺手清理隔离记录与计数 */
    private fun afterRemoved(context: Context, pkg: String) {
        runCatching {
            QuarantineStore.remove(context, pkg)
            ProtectQuarantine.resetCount(pkg)
            ProtectQuarantine.sync(context)
        }
    }

    // ============================================================
    // 隔离
    // ============================================================

    fun quarantine(context: Context, pkg: String, appName: String, reason: String = ""): Result {
        AppLogger.i(TAG, "quarantine $pkg")

        FreezeAbility.forceStop(pkg)

        if (FreezeAbility.isSystemApp(context, pkg)) {
            return Result(Kind.QUARANTINE, pkg, false, message = "系统应用不能隔离")
        }

        val frozen = FreezeAbility.freeze(context, pkg)
        val isOwner = FreezeAbility.isDeviceOwner(context)

        QuarantineStore.add(
            context,
            QuarantineStore.QuarantinedApp(
                packageName = pkg,
                appName = appName.ifBlank { pkg },
                reason = reason,
                quarantinedAt = System.currentTimeMillis()
            )
        )
        ProtectQuarantine.resetCount(pkg)
        val sync = ProtectQuarantine.sync(context)

        val ok = frozen || sync
        val msg = when {
            !ok -> "隔离失败，请检查权限"
            isOwner -> "已用设备所有者冻结，应用无法自行解冻"
            else -> "已冻结并持续压制，解冻会被立刻压回去"
        }
        AppLogger.i(TAG, "quarantine $pkg frozen=$frozen sync=$sync owner=$isOwner")
        return Result(Kind.QUARANTINE, pkg, ok, message = msg)
    }

    /** 解除隔离 */
    fun release(context: Context, pkg: String): Result {
        if (!FreezeAbility.isInstalled(pkg)) {
            QuarantineStore.remove(context, pkg)
            ProtectQuarantine.resetCount(pkg)
            ProtectQuarantine.sync(context)
            return Result(Kind.RELEASE, pkg, true, message = "应用已不存在，已从名单移除")
        }

        // 先把名单撤掉再解冻，否则隔离脚本会立刻把它压回去
        QuarantineStore.remove(context, pkg)
        ProtectQuarantine.resetCount(pkg)
        ProtectQuarantine.sync(context)

        val ok = FreezeAbility.unfreeze(context, pkg)
        val still = FreezeAbility.isFrozen(pkg)
        AppLogger.i(TAG, "release $pkg ok=$ok stillFrozen=$still")

        return when {
            ok -> Result(Kind.RELEASE, pkg, true, message = "已解除隔离")
            still -> Result(Kind.RELEASE, pkg, false, message = "解冻未生效，请检查 Shizuku 或 Root 授权")
            else -> Result(Kind.RELEASE, pkg, false, message = "状态未确认，请稍后重试")
        }
    }
    // ============================================================
    // 解冻超限升级
    // ============================================================

    /**
     * 隔离应用被解冻次数超过上限时的处理。
     *
     * 用户规则：超过 5 次仍反复解冻 → 直接强制删除。
     */
    fun onBreakLimit(context: Context, pkg: String, count: Int): Result {
        AppLogger.w(TAG, "解冻超限 $pkg (${count} 次)，升级为强制删除")
        val r = uninstall(context, pkg)
        return if (r.ok) {
            Result(
                Kind.UNINSTALL, pkg, true,
                message = "反复解冻 $count 次，已强制删除"
            )
        } else {
            Result(
                Kind.UNINSTALL, pkg, false, needManual = true,
                message = "反复解冻 $count 次，但删除失败：" + r.message
            )
        }
    }
}
