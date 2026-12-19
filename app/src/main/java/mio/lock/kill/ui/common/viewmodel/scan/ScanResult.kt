package mio.lock.kill.ui.common.viewmodel.scan

import android.graphics.Bitmap

/**
 * 扫描结果数据结构。
 *
 * 每个 App 一条结果。
 * 只有「命中病毒」或「疑似度 > 0」的 App 才会被放进结果列表。
 */
data class ScanResult(
    /** 包名 */
    val packageName: String,
    /** App 名称 */
    val appName: String,
    /** App 图标（可为 null，取不到就不显示） */
    val icon: Bitmap? = null,

    /** 疑似度百分比 0-100 */
    val suspicionPercent: Int = 0,
    /** 原始风险等级 1-5，0 表示未知 */
    val level: Int = 0,
    /** 是否是确定病毒（命中 virus.package 或 packages 列表时为 true） */
    val isConfirmedVirus: Boolean = false,

    /** 命中病毒列表的条目（可能多条，展示 name + desc） */
    val matchedViruses: List<MatchedVirus> = emptyList(),

    /** 命中签名条数（只算分，不展示具体病毒名） */
    val matchedSignCount: Int = 0,

    /** 命中关键词条数（最多 1 条，但保留 count 结构） */
    val matchedKeywordCount: Int = 0,

    /** 命中包名列表条数（最多 1 条） */
    val matchedPackageCount: Int = 0
) {
    /** 命中项明细，给 UI 直接展示 */
    val matchedSummary: String
        get() {
            val parts = mutableListOf<String>()
            if (matchedViruses.isNotEmpty()) parts.add("病毒库 ${matchedViruses.size} 条")
            if (matchedSignCount > 0) parts.add("签名 $matchedSignCount 条")
            if (matchedKeywordCount > 0) parts.add("关键词 $matchedKeywordCount 条")
            if (matchedPackageCount > 0) parts.add("包名列表 $matchedPackageCount 条")
            return parts.joinToString(" / ")
        }
}

/**
 * 命中病毒列表的条目。
 * 展示时用 virusName + description。
 */
data class MatchedVirus(
    /** 病毒名称 */
    val virusName: String,
    /** 病毒介绍 */
    val description: String,
    /** 提交者 QQ */
    val authorQq: String = "",
    /** 该条规则的等级 1-5 */
    val level: Int = 0
)
