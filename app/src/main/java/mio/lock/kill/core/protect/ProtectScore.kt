package mio.lock.kill.core.protect

import android.content.Context
import mio.lock.kill.ui.md3.page.protect.component.GuardMode

/**
 * 拦截强度评分。
 *
 * 用户能看到"现在防护有多强"，以及每一项分别贡献了多少分，
 * 从而知道该开启什么。满分后界面会有专门的动效。
 *
 * 分值设计原则：
 *  - 提权通道（Shizuku / Root / 设备所有者）是硬前提，占大头
 *  - 模式、保活、检测项属于锦上添花，小幅加分
 *  - 各项独立可加，满分 100
 */
object ProtectScore {

    /** 单项得分 */
    data class Item(
        val key: String,
        val label: String,
        val description: String,
        val current: Int,
        val max: Int,
        /** 是否已达成 */
        val achieved: Boolean,
        /** 达成后该怎么做（未达成时展示） */
        val action: String = ""
    )

    /** 评分总览 */
    data class Result(
        val items: List<Item>,
        val total: Int,
        val max: Int
    ) {
        val percent: Float get() = if (max <= 0) 0f else total.toFloat() / max
        val isFull: Boolean get() = total >= max

        /** 等级描述 */
        val level: String
            get() = when {
                percent >= 1f -> "固若金汤"
                percent >= 0.8f -> "很强"
                percent >= 0.6f -> "良好"
                percent >= 0.4f -> "一般"
                percent >= 0.2f -> "较弱"
                else -> "几乎裸奔"
            }
    }

    // ============================================================
    // 各项分值
    // ============================================================

    private const val S_DEVICE_OWNER = 30      // 设备所有者：最高级防护
    private const val S_PRIVILEGE = 22         // Shizuku / Root：脚本防护的命根子
    private const val S_A11Y = 12              // 无障碍：覆盖层的前提
    private const val S_MODE_NORMAL = 6
    private const val S_MODE_FULL = 8
    private const val S_MODE_AUTO = 10
    private const val S_KEEPALIVE = 8
    private const val S_RESCUE = 5
    private const val S_QUARANTINE = 4
    private const val S_DETECT_EACH = 4        // 每个检测项

    // ============================================================
    // 计算
    // ============================================================

    /**
     * 计算当前得分。
     *
     * 所有判定都走本地可读的信息，不需要联网。
     */
    fun compute(
        context: Context,
        mode: GuardMode,
        keepAliveEnabled: Boolean,
        rescueEnabled: Boolean,
        quarantineCount: Int,
        detectionItems: List<DetectionState>
    ): Result {
        val items = mutableListOf<Item>()

        // ---- 1. 提权通道 ----
        val hasShell = FreezeAbility.hasShell()
        items += Item(
            key = "privilege",
            label = "提权通道",
            description = "Shizuku 或 Root，脚本防护的前提",
            current = if (hasShell) S_PRIVILEGE else 0,
            max = S_PRIVILEGE,
            achieved = hasShell,
            action = "连接 Shizuku"
        )

        // ---- 2. 设备所有者 ----
        val isOwner = FreezeAbility.isDeviceOwner(context)
        items += Item(
            key = "owner",
            label = "设备所有者",
            description = "系统级冻结，应用无法自行解冻",
            current = if (isOwner) S_DEVICE_OWNER else 0,
            max = S_DEVICE_OWNER,
            achieved = isOwner,
            action = "设为设备所有者"
        )

        // ---- 3. 无障碍服务 ----
        val a11yOn = isA11yEnabled(context)
        items += Item(
            key = "a11y",
            label = "无障碍服务",
            description = "拦截覆盖层与窗口压制的载体",
            current = if (a11yOn) S_A11Y else 0,
            max = S_A11Y,
            achieved = a11yOn,
            action = "开启无障碍"
        )

        // ---- 4. 防护模式（现在只有自动一种，恒定满分）----
        items += Item(
            key = "mode",
            label = "防护模式 · " + mode.label,
            description = mode.description,
            current = S_MODE_AUTO,
            max = S_MODE_AUTO,
            achieved = true,
            action = ""
        )

        // ---- 5. 后台保活 ----
        items += Item(
            key = "keepalive",
            label = "后台保活",
            description = "被系统清理后自动拉回",
            current = if (keepAliveEnabled) S_KEEPALIVE else 0,
            max = S_KEEPALIVE,
            achieved = keepAliveEnabled,
            action = "开启保活"
        )

        // ---- 6. 救援监听 ----
        items += Item(
            key = "rescue",
            label = "手动救援",
            description = "音量键唤起处置面板",
            current = if (rescueEnabled) S_RESCUE else 0,
            max = S_RESCUE,
            achieved = rescueEnabled,
            action = "开启救援"
        )

        // ---- 7. 隔离区 ----
        items += Item(
            key = "quarantine",
            label = "隔离区压制",
            description = "已隔离 $quarantineCount 个应用",
            current = if (quarantineCount > 0 || quarantineEnabled(context)) S_QUARANTINE else 0,
            max = S_QUARANTINE,
            achieved = quarantineCount > 0 || quarantineEnabled(context),
            action = "移入隔离区试试"
        )

        // ---- 8. 检测项 ----
        for (d in detectionItems) {
            items += Item(
                key = "detect_" + d.key,
                label = d.label,
                description = d.description,
                current = if (d.enabled) S_DETECT_EACH else 0,
                max = S_DETECT_EACH,
                achieved = d.enabled,
                action = ""
            )
        }

        val total = items.sumOf { it.current }
        val max = items.sumOf { it.max }
        return Result(items, total, max)
    }

    // ============================================================

    private fun isA11yEnabled(context: Context): Boolean = runCatching {
        val raw = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return@runCatching false
        raw.contains(context.packageName)
    }.getOrDefault(false)

    private fun quarantineEnabled(context: Context): Boolean =
        runCatching { ProtectQuarantine.isRunning(context) }.getOrDefault(false)

    /** 检测项状态 */
    data class DetectionState(
        val key: String,
        val label: String,
        val description: String,
        val enabled: Boolean
    )
}
