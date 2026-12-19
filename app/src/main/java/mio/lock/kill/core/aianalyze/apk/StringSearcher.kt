package mio.lock.kill.core.aianalyze.apk

import org.jf.dexlib2.iface.ClassDef
import org.jf.dexlib2.iface.Method
import org.jf.dexlib2.iface.instruction.ReferenceInstruction
import org.jf.dexlib2.iface.reference.StringReference

data class StringHit(
    val className: String,
    val context: String,
)

class StringSearcher(private val cache: DexCache) {

    fun search(keyword: String): List<StringHit> {
        if (keyword.isBlank()) return emptyList()
        val lower = keyword.lowercase()
        val hits = mutableListOf<StringHit>()
        for (cls in cache.allClasses()) {
            val found = findInClass(cls, lower)
            if (found != null) {
                hits.add(StringHit(DexCache.toJavaName(cls.type), found))
                if (hits.size >= 100) break
            }
        }
        return hits
    }

    private fun findInClass(cls: ClassDef, keyword: String): String? {
        for (method in cls.methods) {
            for (inst in method.implementation?.instructions ?: continue) {
                if (inst is ReferenceInstruction) {
                    val ref = inst.reference
                    if (ref is StringReference) {
                        val s = ref.string
                        if (s.contains(keyword, ignoreCase = true)) {
                            return "在 ${method.name} 中: \"${s.take(200)}\""
                        }
                    }
                }
            }
        }
        return null
    }
}
