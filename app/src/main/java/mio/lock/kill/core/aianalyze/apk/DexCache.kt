package mio.lock.kill.core.aianalyze.apk

import org.jf.dexlib2.DexFileFactory
import org.jf.dexlib2.Opcodes
import org.jf.dexlib2.iface.ClassDef
import org.jf.dexlib2.iface.DexFile
import java.io.File
import java.util.zip.ZipFile

/**
 * 加载 APK 内所有 dex，建立「类名 → ClassDef」和「类名 → 所在 dex」的缓存。
 * 一个 APK 只加载一次，之后所有查询走内存。
 */
class DexCache private constructor(
    private val classMap: Map<String, ClassDef>,
    private val dexFiles: List<DexFile>,
) {

    val classNameList: List<String> get() = classMap.keys.toList()

    fun getClass(smaliName: String): ClassDef? = classMap[smaliName]

    fun contains(smaliName: String): Boolean = classMap.containsKey(smaliName)

    fun allClasses(): Collection<ClassDef> = classMap.values

    companion object {

        private const val TAG = "DexCache"

        fun load(apkFile: File, apiLevel: Int = 35): DexCache {
            val opcodes = Opcodes.forApi(apiLevel)
            val dexFiles = mutableListOf<DexFile>()
            val classMap = HashMap<String, ClassDef>(4096)

            // 1. 直接从 APK 里读 classes*.dex
            ZipFile(apkFile).use { zip ->
                val dexEntries = zip.entries().asSequence()
                    .filter { it.name.matches(Regex("classes\\d*\\.dex")) }
                    .sortedBy { it.name }
                    .toList()

                for (entry in dexEntries) {
                    val tmp = File.createTempFile("dex_", ".dex")
                    try {
                        zip.getInputStream(entry).use { input ->
                            tmp.outputStream().use { output -> input.copyTo(output) }
                        }
                        val dex = DexFileFactory.loadDexFile(tmp, opcodes)
                        dexFiles.add(dex)
                        for (cls in dex.classes) {
                            classMap[cls.type] = cls
                        }
                    } finally {
                        tmp.delete()
                    }
                }
            }

            return DexCache(classMap, dexFiles)
        }

        fun toSmaliName(javaName: String): String {
            val path = javaName.replace('.', '/')
            return if (path.startsWith("L") && path.endsWith(";")) path else "L$path;"
        }

        fun toJavaName(smaliName: String): String {
            var s = smaliName
            if (s.startsWith("L")) s = s.substring(1)
            if (s.endsWith(";")) s = s.dropLast(1)
            return s.replace('/', '.')
        }
    }
}
