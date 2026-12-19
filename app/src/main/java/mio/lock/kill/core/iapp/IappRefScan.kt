package mio.lock.kill.core.iapp

/**
 * 从解出的 iyu/ijs 等脚本内容里，扫描出它引用的其它文件名。
 *
 * 移植自 Python 的 parse_references()，包含：
 *  - fn 定义
 *  - 带引号的文件名
 *  - @图片/音频资源
 *  - fe()/f()/w()/open() 等调用参数
 *  - 变量间接引用
 *  - 裸标识符兜底
 * 最后对这些候选补全常见后缀。
 */
object IappRefScan {

    private val SUFFIXES = IappCrypto.ALL_SUFFIXES
    private val REF_CACHE = HashMap<String, Set<String>>()

    private val FN_USAGE = Regex(
        "(?:^|\\s)(?:fe|f|w|for|us|u|open|loadui|loadf|getjs|syso|ufnsui|ns|wv|jv)\\s*\\(\\s*([^,)]+)\\s*\\)"
    )
    private val QUOTED_FILE = Regex(
        "[\"']([^\"']+\\.(?:iyu|myu|ijs|mjs|ijava|mjava|ilua|mlua|java|yul|js|txt|db|json|xml|png|jpg|mp3))[\"']"
    )
    private val AT_RESOURCE = Regex("@([A-Za-z0-9_\\-\\u4e00-\\u9fa5]+\\.(?:png|jpg|jpeg|gif|mp3|mp4|wav|db|txt|json))")
    private val VAR_REF = Regex("(?:s\\.)([A-Za-z_][\\w.]*)")
    private val ANY_QUOTED = Regex("[\"']([^\"']{2,40})[\"']")
    private val ASSIGN_QUOTED = Regex("^([^=]+)=\\s*\"([^\"]*)\"$")

    fun parseReferences(content: ByteArray): Set<String> {
        val text = try {
            String(content, Charsets.UTF_8)
        } catch (_: Exception) {
            return emptySet()
        }
        val cacheKey = IappCrypto.md5Hex(content)
        REF_CACHE[cacheKey]?.let { return it }

        val normalized = text.replace("&lt;", "<").replace("&gt;", ">")
        val candidates = HashSet<String>()
        val varName = HashMap<String, String>()

        // 第一遍：收集函数名与简单变量赋值
        for (rawLine in normalized.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("return") || line.startsWith("--") ||
                line.startsWith("//") || line.startsWith("{") || line.startsWith("}")
            ) continue

            if (line.startsWith("fn ")) {
                val dot = line.indexOf('.')
                val name = if (dot != -1) line.substring(3, dot).trim() else line.substring(3).trim()
                if (name.isNotEmpty() && name.length < 100 && (dot != -1 || !name.contains(' '))) {
                    candidates.add(name)
                }
            }

            if (line.contains('=') && line.contains('"') &&
                !line.startsWith("f(") && !line.startsWith("w(")
            ) {
                val m = ASSIGN_QUOTED.find(line)
                if (m != null) {
                    varName[m.groupValues[1].trim()] = m.groupValues[2]
                }
            }
        }

        // 第二遍：各类引用形式
        for (rawLine in normalized.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("fn ")) {
                val dot = line.indexOf('.')
                val name = if (dot != -1) line.substring(3, dot).trim() else line.substring(3).trim()
                if (name.isNotEmpty() && name.length < 100) candidates.add(name)
            }
            QUOTED_FILE.findAll(line).forEach { candidates.add(it.groupValues[1]) }
            AT_RESOURCE.findAll(line).forEach { candidates.add(it.groupValues[1]) }

            FN_USAGE.findAll(line).forEach { m ->
                val arg = m.groupValues[1].trim().trim('"').trim('\'')
                if (arg.isNotEmpty() && !arg.startsWith("0x") && !arg.toIntOrNull().let { it != null }) {
                    candidates.add(arg)
                }
            }

            VAR_REF.findAll(line).forEach { m ->
                varName[m.groupValues[1]]?.let { candidates.add(it) }
            }

            ANY_QUOTED.findAll(line).forEach { m ->
                val s = m.groupValues[1]
                if (s.isNotEmpty() && s.toIntOrNull() == null &&
                    !s.startsWith("@") && !s.startsWith("#") &&
                    !s.startsWith("http") && !s.startsWith("$") &&
                    !s.startsWith("%") && !s.startsWith("0x") &&
                    !s.startsWith("\\") && !s.contains(' ') &&
                    !s.contains('\n') && !s.contains('=')
                ) {
                    candidates.add(s)
                }
            }
        }

        // 补齐后缀
        val full = HashSet<String>()
        for (c in candidates) {
            val t = c.trim()
            if (t.isEmpty() || t.length > 120) continue
            if (t.startsWith("%")) full.add(t.substring(1))
            full.add(t)
            val lower = t.lowercase()
            if (SUFFIXES.none { lower.endsWith(it) }) {
                for (suf in SUFFIXES) {
                    full.add(t + suf)
                    full.add(lower + suf)
                }
            }
        }

        REF_CACHE[cacheKey] = full
        return full
    }

    fun clearCache() = REF_CACHE.clear()
}
