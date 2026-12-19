package mio.lock.kill.core.aianalyze.js

import mio.lock.kill.core.aianalyze.WorkDir

/**
 * 给 JS 环境注入的原生函数（目前只用于 Kotlin 工具层，
 * JS 侧不直接 IO，IO 走独立工具调用）。
 */
class JsBridge(
    private val smaliProvider: (String) -> String?,
    private val stringSearcher: (String) -> List<String>,
    private val manifestJson: () -> String,
) {

    fun buildJsPrelude(): String = """
        var __bridge_manifest = ${quote(manifestJson())};
    """.trimIndent()

    fun listFiles(path: String): List<String> {
        return try {
            val f = WorkDir.resolve(path)
            if (!f.exists()) emptyList()
            else if (f.isDirectory) f.listFiles()?.map { it.name } ?: emptyList()
            else listOf(f.name)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun readFile(path: String): String? {
        return try {
            val f = WorkDir.resolve(path)
            if (!f.exists() || !f.isFile) null else f.readText()
        } catch (e: Exception) {
            null
        }
    }

    fun writeFile(path: String, content: String): Boolean {
        return try {
            val f = WorkDir.resolve(path)
            f.parentFile?.mkdirs()
            f.writeText(content)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun quote(s: String): String =
        "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
}
