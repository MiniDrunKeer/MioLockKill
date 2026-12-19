package mio.lock.kill.randomizer

/**
 * 包名校验：
 * - 只能包含字母、数字和 .
 * - 至少 2 级
 * - 每段不能为空、不能以数字开头
 */
object PackageNameValidator {

    private val ALLOWED = Regex("^[a-zA-Z0-9.]+$")

    fun validate(input: String): String? {
        if (input.isEmpty()) return "包名不能为空"
        if (!input.matches(ALLOWED)) return "只能包含字母、数字和 ."
        val parts = input.split(".")
        if (parts.size < 2) return "至少需要 2 级包名（如 com.abc）"
        if (parts.any { it.isEmpty() }) return "不能有连续的 . 或开头/结尾是 ."
        if (parts.any { it.first().isDigit() }) return "每段不能以数字开头"
        return null
    }

    /** 是否合法 */
    fun isValid(input: String): Boolean = validate(input) == null
}

