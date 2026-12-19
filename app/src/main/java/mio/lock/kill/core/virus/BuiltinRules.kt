package mio.lock.kill.core.virus

/**
 * 内置规则占位。
 *
 * 病毒库规则全部来自远程文档，不在客户端写死任何包名或关键词，
 * 避免规则过期后误伤正常应用。这里只保留空实现，供首次启动兜底。
 */
object BuiltinRules {

    /** 规则版本 */
    const val VERSION = 1

    /** 空规则集：本地不再内置任何名单 */
    fun rules(): List<VirusEntry> = emptyList()

    /** 兼容旧代码的 JSON 访问入口 */
    val JSON: String get() = """{"version":1,"rules":[]}"""
}
