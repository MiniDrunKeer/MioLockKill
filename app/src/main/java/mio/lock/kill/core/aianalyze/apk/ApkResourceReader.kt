package mio.lock.kill.core.aianalyze.apk

import com.reandroid.apk.ApkModule
import java.io.File
import java.util.zip.ZipFile

object ApkResourceReader {

    fun listResources(apkFile: File, prefix: String = "res/"): List<String> {
        return try {
            ZipFile(apkFile).use { zip ->
                zip.entries().asSequence()
                    .filter { it.name.startsWith(prefix) && !it.isDirectory }
                    .map { it.name }
                    .sorted()
                    .toList()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun readResource(apkFile: File, path: String, maxBytes: Int = 65536): String? {
        return try {
            when {
                path == "AndroidManifest.xml" -> readManifest(apkFile)
                path.endsWith(".xml") -> readBinaryXml(apkFile, path)
                path == "resources.arsc" ->
                    "（resources.arsc 是二进制资源表。请用 list_resources(\"res/\") 列出具体资源文件，再逐个读取。）"
                else -> readRawOrHex(apkFile, path, maxBytes)
            }
        } catch (e: Throwable) {
            "读取失败：${e.javaClass.simpleName}: ${e.message}"
        }
    }

    // ==================== Manifest ====================

    private fun readManifest(apkFile: File): String? {
        val module = ApkModule.loadApkFile(apkFile)
        val manifest = module.androidManifest ?: return null
        return try {
            "【AndroidManifest.xml（已解码为明文）】\n" + manifest.toString()
        } catch (e: Throwable) {
            "Manifest 解码失败：${e.message}"
        }
    }

    // ==================== 二进制 XML ====================

    private fun readBinaryXml(apkFile: File, path: String): String? {
        val module = ApkModule.loadApkFile(apkFile)
        return try {
            val doc = module.getResXmlDocument(path)
            if (doc != null) {
                val xml = doc.toXml(true)?.toString() ?: doc.toString()
                "【$path（已解码为明文 XML）】\n$xml"
            } else {
                readRawOrHex(apkFile, path, 65536)
            }
        } catch (e: Throwable) {
            "二进制 XML 解码失败：${e.message}\n" + (readRawOrHex(apkFile, path, 65536) ?: "无法读取")
        }
    }

    // ==================== raw / 普通文件 ====================

    private fun readRawOrHex(apkFile: File, path: String, maxBytes: Int): String? {
        return ZipFile(apkFile).use { zip ->
            val entry = zip.getEntry(path) ?: return null
            val bytes = zip.getInputStream(entry).use { it.readBytes() }
            val take = bytes.take(maxBytes)
            val isText = take.all { b ->
                val c = b.toInt() and 0xFF
                c in 0x20..0x7E || c == 0x09 || c == 0x0A || c == 0x0D
            }
            if (isText) {
                "【类型：文本】长度=${bytes.size}\n${String(take.toByteArray())}"
            } else {
                val hex = take.joinToString("") { "%02x".format(it) }
                val ascii = take.map { b ->
                    val c = b.toInt() and 0xFF
                    if (c in 0x20..0x7E) c.toChar() else '.'
                }.joinToString("")
                "【类型：二进制】长度=${bytes.size}\n【Hex 前 ${take.size} 字节】\n$hex\n【ASCII 预览】\n$ascii"
            }
        }
    }
}
