package mio.lock.kill.sponsor

import java.math.BigDecimal

data class Sponsor(
    val id: Int = 0,
    val rank: Int = 0,
    val username: String = "",
    val qq: String = "",
    val money: String = "",
    val addtime: String = ""
) {
    /** QQ 头像（qlogo CDN，实测 200 image/jpeg） */
    val avatarUrl: String
        get() = if (qq.isBlank()) "" else "https://q1.qlogo.cn/g?b=qq&nk=$qq&s=100"

    /** 打码 QQ，列表里展示用 */
    val qqMasked: String
        get() = if (qq.length <= 4) qq
                else qq.substring(0, 3) + "***" + qq.substring(qq.length - 2)

    /** 展示名：昵称为空时回退到打码 QQ */
    val displayName: String
        get() = username.ifBlank { qqMasked.ifBlank { "匿名" } }

    /** 头像加载失败或没有 QQ 时的占位字符 */
    val fallbackInitial: String
        get() = displayName.trim().firstOrNull()?.uppercase() ?: "?"

    /** 金额数值，解析失败按 0 计 */
    val amount: BigDecimal
        get() = money.trim().toBigDecimalOrNull() ?: BigDecimal.ZERO

    /** 形如 "¥33"、"¥7.8"（整数不带小数） */
    val moneyText: String
        get() {
            val v = amount.stripTrailingZeros()
            return "¥" + if (v.scale() <= 0) v.toBigInteger().toString() else v.toPlainString()
        }
}

/**
 * 按金额降序排序，金额相同则按 rank / id 稳定排列。
 *
 * 头像墙的几何算法按“到圆心距离升序”放置，
 * 所以这个顺序直接决定位置：金额最大的落在正中心。
 */
internal fun List<Sponsor>.sortedByAmountDesc(): List<Sponsor> =
    sortedWith(
        compareByDescending<Sponsor> { it.amount }
            .thenBy { if (it.rank > 0) it.rank else Int.MAX_VALUE }
            .thenBy { it.id }
    )
