package mio.lock.kill.core.aianalyze.apk

import java.io.File

object ApkIndexer {

    /**
     * 扫描 APK，返回包名 → 类名列表（Java 全限定名）的索引。
     * AI 问「这个包下有什么类」时用。
     */
    fun buildPackageIndex(cache: DexCache): Map<String, List<String>> {
        val map = HashMap<String, MutableList<String>>()
        for (cls in cache.allClasses()) {
            val java = DexCache.toJavaName(cls.type)
            val pkg = java.substringBeforeLast('.', "")
            map.getOrPut(pkg) { mutableListOf() }.add(java)
        }
        return map.mapValues { it.value.sorted() }
    }

    /**
     * 只返回主包（app 自己的代码）下的类，过滤掉 androidx / kotlin / okhttp 等三方库。
     */
    fun appClasses(cache: DexCache, appPackage: String): List<String> {
        val prefix = "$appPackage."
        return cache.allClasses()
            .map { DexCache.toJavaName(it.type) }
            .filter { it.startsWith(prefix) }
            .sorted()
    }
}
