package mio.lock.kill.ui.common.viewmodel.kpm

/**
 * KPM 版本对接表。
 *
 * 每次更新 MioKPM.kpm 时，**必须**同步修改下面的常量：
 *
 * 1. [BUNDLED_KERNEL_VERSION] —— 与内核模块里 `V:Q` 返回的版本号完全一致
 *    （内核侧是 mio_common.h 里的 MIO_VERSION）
 * 2. [BUNDLED_MODULE_VERSION] —— App 打包的 MioKPM.kpm 对应的构建版本，
 *    仅用于界面展示与日志，不参与兼容性判断
 *
 * 版本号格式统一 `vX.YY`（如 `v2.01`）。比较时按数字段逐段对比，
 * 不依赖字符串字典序，避免 `v2.10 < v2.9` 这种误判。
 */
object KpmVersions {

    /** App 内置内核模块（assets/MioKPM.kpm）的版本号，需与内核 `V:Q` 输出一致 */
    const val BUNDLED_KERNEL_VERSION = "v2.02"

    /** App 侧打包记录用的构建版本，与内核版本保持一致即可 */
    const val BUNDLED_MODULE_VERSION = "v2.02"

    /** 内核模块名（`kpatch kpm ctl0` 的第一个参数） */
    const val MODULE_NAME = "MioKPM"

    /** 控制协议密码前缀 */
    const val CONTROL_PASSWORD = "Mio520"

    /** 自定义目录防护默认不限制条数；内核侧规则表按需扩容 */
    const val UNLIMITED_DIRS = -1

    /** 拦截记录环形缓冲区容量范围与默认值 */
    const val MIN_RECORD_CAPACITY = 1
    const val MAX_RECORD_CAPACITY = 64
    const val DEFAULT_RECORD_CAPACITY = 16

    enum class VStatus {
        /** 内核版本与 App 内置版本一致 */
        MATCH,

        /** 内核版本比 App 内置的新，App 可能缺少对应控制项 */
        APP_OLDER,

        /** 内核版本比 App 内置的旧，建议重新加载 */
        KERNEL_OLDER,

        /** 内核不支持 `V:Q`（老版本），无法读取版本号 */
        UNSUPPORTED,

        /** 解析失败 */
        UNKNOWN
    }

    data class CompareResult(
        val status: VStatus,
        /** 内核侧版本号原始文本，读取失败时为空 */
        val kernelVersion: String = "",
        /** App 内置版本号 */
        val appVersion: String = BUNDLED_KERNEL_VERSION
    ) {
        /** 是否建议重新加载模块 */
        val needsReload: Boolean
            get() = status == VStatus.UNSUPPORTED || status == VStatus.KERNEL_OLDER

        /** 是否需要在界面上提示 */
        val shouldWarn: Boolean
            get() = status != VStatus.MATCH
    }

    /**
     * 解析 `V:Q` 的返回值。
     * 正常返回 `v2.01`；老版本可能返回 `A`、空串，或整行被拒绝。
     * 返回 null 表示这个内核不支持版本查询。
     */
    fun parseKernelVersion(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (text.equals("A", ignoreCase = true)) return null
        if (text.contains("deny", ignoreCase = true)) return null
        if (text.contains("err", ignoreCase = true)) return null
        val match = Regex("""[vV]?\d+(?:\.\d+)+""").find(text) ?: return null
        val matched = match.value
        return if (matched.startsWith("v", true)) matched else "v$matched"
    }

    /** 把 `v2.01` 拆成 `[2, 1]`，非数字段按 0 处理 */
    private fun segments(version: String): List<Int> =
        version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .split('.')
            .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }

    /**
     * 比较两个版本号。
     * @return 负数表示 [a] 比 [b] 旧，0 表示相同，正数表示 [a] 比 [b] 新
     */
    fun compare(a: String, b: String): Int {
        val sa = segments(a)
        val sb = segments(b)
        for (i in 0 until maxOf(sa.size, sb.size)) {
            val diff = (sa.getOrNull(i) ?: 0) - (sb.getOrNull(i) ?: 0)
            if (diff != 0) return diff
        }
        return 0
    }

    /** 用 `V:Q` 原始输出生成对比结果 */
    fun evaluate(raw: String?): CompareResult {
        val kernel = parseKernelVersion(raw)
            ?: return CompareResult(status = VStatus.UNSUPPORTED, kernelVersion = "")
        return when {
            compare(kernel, BUNDLED_KERNEL_VERSION) == 0 -> CompareResult(VStatus.MATCH, kernel)
            compare(kernel, BUNDLED_KERNEL_VERSION) < 0 -> CompareResult(VStatus.KERNEL_OLDER, kernel)
            else -> CompareResult(VStatus.APP_OLDER, kernel)
        }
    }
}
