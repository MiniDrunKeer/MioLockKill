package mio.lock.kill.core.iapp

import java.io.File
import java.util.zip.ZipFile

/**
 * 从 iApp 打包的 APK 中提取解密所需参数。
 *
 * 与 Python 版一一对应：清单解析、so 密钥、引擎探测、DexKey、签名证书。
 * 提取失败时返回空值，交给界面让用户补填。
 */
object IappApkParser {

    data class Extracted(
        var packageName: String? = null,
        var versionName: String? = null,
        var versionCode: Int? = null,
        var label: String? = null,
        var soKey: String? = null,
        var dexKey: Int? = null,
        var version: String? = null,
        var hasSignature: Boolean = false,
        var enc: ByteArray? = null,
        var libSoPath: String? = null,
        var soData: ByteArray? = null,
        var signatureDer: ByteArray? = null,
        var errors: MutableList<String> = mutableListOf()
    ) {
        val isComplete: Boolean
            get() = !label.isNullOrBlank() &&
                    !versionName.isNullOrBlank() &&
                    !packageName.isNullOrBlank() &&
                    versionCode != null &&
                    !soKey.isNullOrBlank() &&
                    dexKey != null
    }

    private const val SO_NAME = "libygsiyu.so"
    private val ARCH_ORDER = listOf("arm64-v8a", "armeabi-v7a", "armeabi", "x86_64", "x86")

    fun parse(apkPath: String): Extracted {
        val out = Extracted()
        ZipFile(File(apkPath)).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()

            // 1. AndroidManifest
            if (names.contains("AndroidManifest.xml")) {
                runCatching {
                    val info = AxmlParser.parse(zip.getInputStream(zip.getEntry("AndroidManifest.xml")!!).readBytes())
                    out.packageName = info["package"] as? String
                    out.versionName = info["versionName"] as? String
                    out.versionCode = (info["versionCode"] as? Number)?.toInt()
                    out.label = info["label"] as? String
                }.onFailure { out.errors += "解析 AndroidManifest 失败: ${it.message}" }
            } else {
                out.errors += "APK 中没有 AndroidManifest.xml"
            }

            // 2. so 密钥
            for (arch in ARCH_ORDER) {
                val p = "lib/$arch/$SO_NAME"
                if (names.contains(p)) {
                    runCatching {
                        val data = zip.getInputStream(zip.getEntry(p)!!).readBytes()
                        out.soData = data
                        out.soKey = extractSoKey(data)
                        out.version = detectVersion(data)
                    }.onFailure { out.errors += "读取 $p 失败: ${it.message}" }
                    break
                }
            }
            if (out.soKey == null) out.errors += "未在 so 中找到 sokey"

            // 3. DexKey
            for (n in names.filter { it.endsWith(".dex") }.sorted()) {
                runCatching {
                    val dk = DexKeyFinder.find(zip.getInputStream(zip.getEntry(n)!!).readBytes())
                    if (dk != null) {
                        out.dexKey = dk
                        return@runCatching
                    }
                }
            }
            if (out.dexKey == null) out.errors += "未在 dex 中找到 DexKey"

            // 4. 签名校验开关
            if (names.contains("assets/extra_conf1g.xml")) {
                runCatching {
                    val conf = zip.getInputStream(zip.getEntry("assets/extra_conf1g.xml")!!).readBytes()
                    out.hasSignature = !String(conf, Charsets.UTF_8).contains("<signature>1</signature>")
                }
            }

            // 5. 加密载荷
            if (names.contains("assets/lib.so")) {
                runCatching {
                    out.enc = zip.getInputStream(zip.getEntry("assets/lib.so")!!).readBytes()
                    out.libSoPath = "assets/lib.so"
                }.onFailure { out.errors += "读取 assets/lib.so 失败" }
            }
        }

        // 6. 签名证书
        if (out.hasSignature && out.version != "v4") {
            out.signatureDer = SignatureExtractor.extract(apkPath)
            if (out.signatureDer == null) out.errors += "未能提取签名证书，请手动填写"
        }
        return out
    }

    /** 从 so 中匹配 sokey：10 位大写字母数字 + 固定后缀 */
    fun extractSoKey(so: ByteArray): String? {
        // 情形一：[A-Z0-9]{10} + SUFFIX
        val suffixBytes = IappCrypto.SUFFIX.toByteArray(Charsets.US_ASCII)
        val idx = IappCrypto.indexOf(so, suffixBytes)
        if (idx >= 10) {
            val candidate = String(so, idx - 10, 10, Charsets.US_ASCII)
            if (candidate.all { it in 'A'..'Z' || it in '0'..'9' }) return candidate
        }
        // 情形二：4 位 + 若干 \x00 + "aa" + 若干 \x00 + "lib.so"
        val re = Regex("[A-Za-z0-9]{4}(?:\\x00)*aa(?:\\x00)*lib\\.so")
        val m = re.find(String(so, Charsets.ISO_8859_1))
        return m?.groupValues?.get(0)?.take(4)
    }

    /** 引擎版本探测 */
    fun detectVersion(so: ByteArray): String? {
        val s = String(so, Charsets.ISO_8859_1)
        return when {
            s.contains("_ZN4iapp4mete") -> "mete"
            s.contains("NSt3__1") -> "old"
            Regex("[A-Za-z0-9]{4}(?:\\x00)*aa(?:\\x00)*lib\\.so").containsMatchIn(s) -> "v4"
            s.contains("NSt6__ndk11") -> {
                val hasV2 = containsBytes(so, IappCrypto.hex("afb97b38b3eca61e")) ||
                        containsBytes(so, IappCrypto.hex("afdeb9ee"))
                if (hasV2) "new2" else "new"
            }
            else -> null
        }
    }

    private fun containsBytes(hay: ByteArray, needle: ByteArray): Boolean =
        IappCrypto.indexOf(hay, needle) >= 0
}

/**
 * 极简实现：仅解析二进制 AXML 的字符串池与 start-tag 属性，
 * 足以取出 package / versionCode / versionName / label。
 */
object AxmlParser {

    fun parse(data: ByteArray): Map<String, Any?> {
        val result = HashMap<String, Any?>()
        var strings = emptyList<String>()
        var offset = 8
        val n = data.size

        while (offset + 8 <= n) {
            val type = u16(data, offset)
            val headerSize = u16(data, offset + 2)
            val chunkSize = u32(data, offset + 4)
            if (chunkSize <= 0 || offset + chunkSize > n) break

            when (type) {
                0x0001 -> strings = readStringPool(data, offset)
                0x0102 -> readStartTag(data, offset, strings, result)
            }
            offset += chunkSize
        }
        return result
    }

    private fun readStringPool(d: ByteArray, o: Int): List<String> {
        val count = u32(d, o + 8)
        val flags = u32(d, o + 16)
        val stringsStart = u32(d, o + 20)
        val utf8 = (flags and 0x100) != 0
        val offsets = IntArray(count) { u32(d, o + 28 + it * 4) }
        return offsets.map { rel ->
            runCatching {
                var p = o + stringsStart + rel
                if (utf8) {
                    var len = d[p].toInt() and 0xFF
                    p++
                    if (len and 0x80 != 0) { p++ }
                    var blen = d[p].toInt() and 0xFF
                    p++
                    if (blen and 0x80 != 0) {
                        blen = ((blen and 0x7F) shl 8) or (d[p].toInt() and 0xFF)
                        p++
                    }
                    String(d, p, blen, Charsets.UTF_8)
                } else {
                    val len = u16(d, p)
                    p += 2
                    String(d, p, len * 2, Charsets.UTF_16LE)
                }
            }.getOrDefault("")
        }
    }

    private fun readStartTag(d: ByteArray, o: Int, strings: List<String>, out: MutableMap<String, Any?>) {
        fun str(i: Int) = strings.getOrElse(i) { "" }
        val attrStart = u16(d, o + 24)
        val attrSize = u16(d, o + 26).let { if (it == 0) 20 else it }
        val attrCount = u16(d, o + 28)
        var p = o + 16 + attrStart

        repeat(attrCount.coerceAtMost(200)) {
            if (p + 20 > d.size) return
            val nameIdx = u32(d, p + 4)
            val rawValue = u32(d, p + 8)
            val dataType = d[p + 15].toInt() and 0xFF
            val dataVal = u32(d, p + 16)
            val name = str(nameIdx)

            val value: Any? = when (dataType) {
                0x03 -> if (rawValue != 0xFFFFFFFF.toInt()) str(rawValue) else str(dataVal)
                0x10 -> dataVal
                0x11 -> dataVal
                0x12 -> dataVal != 0
                0x01 -> "@0x${dataVal.toString(16)}"
                else -> dataVal
            }
            when (name) {
                "package" -> out["package"] = value
                "versionCode" -> out["versionCode"] = value
                "versionName" -> out["versionName"] = value
                "label" -> if (value is String) out["label"] = value
            }
            p += attrSize
        }
    }

    private fun u16(d: ByteArray, o: Int) = (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8)
    private fun u32(d: ByteArray, o: Int) =
        (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8) or
                ((d[o + 2].toInt() and 0xFF) shl 16) or ((d[o + 3].toInt() and 0xFF) shl 24)
}

/**
 * 从 dex 中定位 `Lcom/iapp/app/f;` 类里的 8 位数字常量，即为 DexKey。
 */
object DexKeyFinder {

    private val TARGET_CLASSES = setOf("Lcom/iapp/app/f;", "Lcom/iapp/app/f\$b;")

    fun find(dex: ByteArray): Int? {
        return runCatching {
            val stringIdsSize = u32(dex, 56)
            val stringIdsOff = u32(dex, 60)
            val typeIdsSize = u32(dex, 64)
            val typeIdsOff = u32(dex, 68)
            val classDefsSize = u32(dex, 96)
            val classDefsOff = u32(dex, 100)

            val strings = ArrayList<String>(stringIdsSize.coerceAtMost(200000))
            for (i in 0 until stringIdsSize.coerceAtMost(300000)) {
                val so = u32(dex, stringIdsOff + i * 4)
                strings.add(readMutf8(dex, so))
            }

            val types = ArrayList<String>(typeIdsSize.coerceAtMost(50000))
            for (i in 0 until typeIdsSize.coerceAtMost(100000)) {
                val idx = u32(dex, typeIdsOff + i * 4)
                types.add(strings.getOrElse(idx) { "" })
            }

            val targetTypeIdx = types.withIndex().filter { it.value in TARGET_CLASSES }.map { it.index }
            if (targetTypeIdx.isEmpty()) return null

            for (ci in targetTypeIdx) {
                for (cd in 0 until classDefsSize) {
                    val co = classDefsOff + cd * 32
                    if (co + 32 > dex.size) break
                    if (u32(dex, co) != ci) continue
                    val codeOff = u32(dex, co + 24)
                    if (codeOff == 0 || codeOff >= dex.size) continue
                    val consts = scanClassDataForConsts(dex, codeOff)
                    return consts.minOrNull()
                }
            }
            null
        }.getOrNull()
    }

    private fun scanClassDataForConsts(dex: ByteArray, classDataOff: Int): Set<Int> {
        val consts = HashSet<Int>()
        var p = classDataOff
        var v = 0
        var shift = 0
        // 读取 4 个 uleb128：staticFields, instanceFields, directMethods, virtualMethods
        val counts = IntArray(4)
        for (k in 0 until 4) {
            v = 0; shift = 0
            while (true) {
                val b = dex[p++].toInt() and 0xFF
                v = v or ((b and 0x7F) shl shift)
                if (b and 0x80 == 0) break
                shift += 7
            }
            counts[k] = v
        }
        // 跳过字段
        repeat(counts[0] + counts[1]) {
            uleb(dex, p).also { p = it.second }
            uleb(dex, p).also { p = it.second }
        }
        // 方法
        repeat(counts[2] + counts[3]) {
            uleb(dex, p).also { p = it.second }
            uleb(dex, p).also { p = it.second }
            val r = uleb(dex, p); p = r.second
            val codeOff = r.first
            if (codeOff != 0 && codeOff + 16 <= dex.size) {
                scanCode(dex, codeOff, consts)
            }
        }
        return consts
    }

    private fun scanCode(dex: ByteArray, codeOff: Int, out: MutableSet<Int>) {
        val insnsSize = u32(dex, codeOff + 12)
        var p = codeOff + 16
        val end = minOf(p + insnsSize * 2, dex.size)
        while (p < end) {
            val op = dex[p].toInt() and 0xFF
            when {
                // const vAA, #+BBBBBBBB  —— 指令占 3 个 16 位码元
                op == 0x14 && p + 6 <= end -> {
                    val v = u32(dex, p + 2)
                    if (v in 100000..99999999) out.add(v)
                    p += 6
                }
                // const/16 vAA, #+BBBB —— 占 2 个码元
                op == 0x13 && p + 4 <= end -> {
                    val v = ((dex[p + 2].toInt() and 0xFF) or ((dex[p + 3].toInt() and 0xFF) shl 8))
                    if (v in 100000..99999999) out.add(v)
                    p += 4
                }
                // 其余指令按 1 个码元前进
                else -> p += 2
            }
        }
    }

    private fun uleb(d: ByteArray, start: Int): Pair<Int, Int> {
        var p = start
        var result = 0
        var shift = 0
        while (true) {
            val b = d[p++].toInt() and 0xFF
            result = result or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) break
            shift += 7
        }
        return result to p
    }

    private fun readMutf8(d: ByteArray, off: Int): String {
        var p = off
        var len = 0
        var shift = 0
        while (true) {
            val b = d[p++].toInt() and 0xFF
            len = len or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) break
            shift += 7
        }
        val sb = StringBuilder(len)
        var count = 0
        while (count < len && p < d.size) {
            val b = d[p++].toInt() and 0xFF
            when {
                b < 0x80 -> { sb.append(b.toChar()); count++ }
                b in 0xC0..0xDF -> {
                    if (p >= d.size) break
                    sb.append((((b and 0x1F) shl 6) or (d[p++].toInt() and 0x3F)).toChar()); count++
                }
                b in 0xE0..0xEF -> {
                    if (p + 1 >= d.size) break
                    val c = ((b and 0x0F) shl 12) or
                            ((d[p++].toInt() and 0x3F) shl 6) or (d[p++].toInt() and 0x3F)
                    sb.append(c.toChar()); count++
                }
                else -> { p += 3; count++ }
            }
        }
        return sb.toString()
    }

    private fun u32(d: ByteArray, o: Int) =
        (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8) or
                ((d[o + 2].toInt() and 0xFF) shl 16) or ((d[o + 3].toInt() and 0xFF) shl 24)
}

/**
 * 提取 APK 签名证书 DER：优先 META-INF 下的 .RSA/.DSA/.EC，其次 APK Signing Block。
 */
object SignatureExtractor {

    fun extract(apkPath: String): ByteArray? {
        // 1. META-INF/*.RSA
        runCatching {
            ZipFile(File(apkPath)).use { z ->
                val entry = z.entries().asSequence().firstOrNull {
                    it.name.startsWith("META-INF/") &&
                            (it.name.endsWith(".RSA") || it.name.endsWith(".DSA") || it.name.endsWith(".EC"))
                } ?: return@use
                val certs = findCerts(z.getInputStream(entry).readBytes())
                if (certs.isNotEmpty()) return certs.first()
            }
        }
        // 2. APK Signing Block v2/v3
        runCatching {
            val data = File(apkPath).readBytes()
            val magic = "APK Sig Block 42".toByteArray(Charsets.US_ASCII)
            val magicPos = IappCrypto.indexOf(data, magic)
            if (magicPos > 0) {
                val size = (0 until 8).fold(0L) { acc, i ->
                    acc or ((data[magicPos - 8 + i].toLong() and 0xFF) shl (8 * i))
                }
                var p = (magicPos - size + 8).toInt() + 8
                while (p < magicPos - 24) {
                    val sz = (0 until 8).fold(0L) { acc, i ->
                        acc or ((data[p + i].toLong() and 0xFF) shl (8 * i))
                    }
                    val id = (0..3).fold(0) { acc, i -> acc or ((data[p + 8 + i].toInt() and 0xFF) shl (8 * i)) }
                    if (id == 0x7109871a || id == 0x1b93ad61 || id == -825851894) {
                        val start = p + 12
                        val end = start + sz.toInt()
                        if (end <= data.size) {
                            val certs = findCerts(data.copyOfRange(start, end))
                            if (certs.isNotEmpty()) return certs.first()
                        }
                    }
                    p += 12 + sz.toInt()
                }
            }
        }
        return null
    }

    /** 在 DER 流中定位 X.509 证书 */
    fun findCerts(data: ByteArray): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        var i = 0
        val n = data.size
        while (i < n - 4) {
            if ((data[i].toInt() and 0xFF) == 0x30 && (data[i + 1].toInt() and 0xFF) == 0x82) {
                val len = ((data[i + 2].toInt() and 0xFF) shl 8) or (data[i + 3].toInt() and 0xFF)
                if (len in 200..(n - i - 4)) {
                    val o = i + 4
                    val cn = o + len
                    if (o + 4 < cn && (data[o].toInt() and 0xFF) == 0x30) {
                        val tbs = if ((data[o + 1].toInt() and 0xFF) == 0x82) {
                            ((data[o + 2].toInt() and 0xFF) shl 8) or (data[o + 3].toInt() and 0xFF)
                        } else {
                            data[o + 2].toInt() and 0xFF
                        }
                        if (tbs in 100 until (len - 4)) {
                            out.add(data.copyOfRange(i, cn))
                            i = cn
                            continue
                        }
                    }
                }
            }
            i++
        }
        return out
    }
}
