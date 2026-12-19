package mio.lock.kill.core.iapp

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * iApp 静态解密的核心密码学实现，移植自 Python 版本。
 *
 * 关键点：Python 里大量使用有符号字节（s8）参与算术，
 * Java 的 Byte 本身就是有符号的，但转 Int 时要显式处理，
 * 这里的 `Byte.s8()` 就是统一入口，避免符号扩展出错。
 */
object IappCrypto {

    const val SUFFIX = "QQQQQQQQQQWWWWWWWWWWEE"

    private val K_XOR_OLD = hex("e24825e78046e33c3c1e251d4e0555e169a818ca")
    private val K_SLKY_OLD = hex("e25f487325c6e711807c46c3e31d3c977c771e01")
    private val K_XOR_NEW = hex("07d9551b6d5b9bb058421b9d739475074bcec8da177937bdc7d7e4a2bdcd2704")
    private val K_SLKY_NEW = hex("07dad9c1553c1bfb6d885b919baab0fe58a042c21b489d3673259407754407c54b97cee4c8")
    private val K_SLKY_V2 = hex("afdeb9ee7b003855b352ec9fa6a41ed97cf5b7f3d9")
    private val K_XOR_V2 = hex("afb97b38b3eca61e7cb7d9e336153a9c8c03355085")

    /**
     * 引擎版本表。
     * mete / v4 没有静态密钥，需要从 so 中动态扫描。
     * 可变：动态密钥库命中时会临时注册 "__dyn__"。
     */
    data class VerKeys(val kSlky: ByteArray?, val kXor: ByteArray?)

    val VERSIONS: MutableMap<String, VerKeys> = mutableMapOf(
        "new" to VerKeys(K_SLKY_NEW, K_XOR_NEW),
        "new2" to VerKeys(K_SLKY_V2, K_XOR_V2),
        "old" to VerKeys(K_SLKY_OLD, K_XOR_OLD),
        "mete" to VerKeys(null, null),
        "v4" to VerKeys(null, null)
    )

    /** 动态密钥库注册，供扫描兜底使用 */
    fun registerDynamicVersion(tag: String, kSlky: ByteArray?, kXor: ByteArray?) {
        VERSIONS[tag] = VerKeys(kSlky, kXor)
    }

    /** 探测顺序：优先新版 */
    val DETECT_ORDER = listOf("new2", "new", "mete", "old")

    val ALL_SUFFIXES = listOf(
        ".iyu", ".myu", ".ijs", ".mjs", ".ijava", ".mjava",
        ".ilua", ".mlua", ".java", ".yul", ".js"
    )

    /** 用于验证解密的文件名，命中说明密钥正确 */
    val FILTER_FILES = listOf("import.mjs", "import.mlua", "mian.iyu")

    // ================= 基础工具 =================

    fun hex(s: String): ByteArray {
        val cleaned = s.replace(Regex("\\s+"), "")
        val out = ByteArray(cleaned.length / 2)
        for (i in out.indices) {
            out[i] = cleaned.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    /** Python 的 b'\x00' 截断：遇到 0 就到此为止 */
    fun ByteArray.cutAtNul(): ByteArray {
        val i = indexOf(0)
        return if (i >= 0) copyOfRange(0, i) else this
    }

    /** 有符号字节 -> Int，等价于 Python 的 s8() */
    fun Byte.s8(): Int = this.toInt()

    fun md5Hex(data: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(data).toHex()

    fun md5Hex(s: String): String = md5Hex(s.toByteArray(Charsets.UTF_8))

    fun xorCycle(data: ByteArray, key: ByteArray): ByteArray {
        if (key.isEmpty()) return data
        val out = ByteArray(data.size)
        for (i in data.indices) {
            out[i] = (data[i].toInt() xor key[i % key.size].toInt()).toByte()
        }
        return out
    }

    private fun unpadPkcs5(data: ByteArray): ByteArray {
        if (data.isEmpty()) return data
        val n = data.last().toInt() and 0xFF
        if (n in 1..16 && n <= data.size) {
            var ok = true
            for (i in data.size - n until data.size) {
                if ((data[i].toInt() and 0xFF) != n) {
                    ok = false
                    break
                }
            }
            if (ok) return data.copyOfRange(0, data.size - n)
        }
        return data
    }

    /** AES-CBC，IV 与 Key 相同，PKCS5 去填充 */
    fun aesDecrypt(data: ByteArray, key16: ByteArray): ByteArray {
        require(key16.size == 16) { "AES key 必须是 16 字节，实际 ${key16.size}" }
        val cipher = Cipher.getInstance("AES/CBC/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key16, "AES"), IvParameterSpec(key16))
        return unpadPkcs5(cipher.doFinal(data))
    }

    // ================= slky（核心密钥派生） =================

    private val xorTabCache = HashMap<Int, ByteArray>()

    private fun xorTable(kb: Int): ByteArray = xorTabCache.getOrPut(kb) {
        ByteArray(256) { (it xor kb).toByte() }
    }

    /**
     * 移植自 Python 的 slky()。
     *
     * 注意 c_div 用的是截断除法（Python 的 int(a/b) 对大数会走浮点，
     * 这里值域很小，直接用整数除法即可），c_mod 同理。
     */
    fun slky(key1: ByteArray, key2In: ByteArray?, ver: String): ByteArray {
        val key2 = key2In ?: ByteArray(0)
        val l1 = key1.size
        val l2 = key2.size
        require(l1 > 0) { "slky key1 不能为空" }

        val sum = key1.sumOf { it.s8() }
        val t = l1 + sum
        val d = (t + key1[0].s8() * key1[l1 - 1].s8()) / l1
        val k = t / l1
        val m = (t - k * l1) + l2

        var buf = ByteArray(key1.size + d.toString().toByteArray().size + key2.size)
        key1.copyInto(buf)
        d.toString().toByteArray().copyInto(buf, key1.size)
        key2.copyInto(buf, key1.size + d.toString().toByteArray().size)

        val kb = k and 0xFF
        buf = buf.translateXor(kb)

        val tr = ByteArray(16)
        MessageDigest.getInstance("MD5").digest(buf).copyInto(tr, 0, 0, 16)

        val tl = 16
        val xg = 8
        val xk = 8 + m
        val kSlky = VERSIONS[ver]?.kSlky?.cutAtNul()

        for (i in 0 until tl) {
            var c = tr[i]
            // Python: level = abs(s8(c)) % tl
            // s8(c) 把 128..255 转成负数，abs 后结果 = (c & 0xFF) % 16，
            // 这里用 and 0xFF 直接算，结果完全等价且不会越界
            val level = (c.toInt() and 0xFF) % tl
            if (level > xg) {
                c = ((c.s8() xor xk) and 0xFF).toByte()
                tr[i] = c
            }
            val old = tr[level]
            tr[level] = tr[i]
            tr[i] = if (kSlky == null) old
            else (kSlky[i % kSlky.size].toInt() xor old.toInt()).toByte()
        }
        return tr
    }

    private fun ByteArray.translateXor(kb: Int): ByteArray {
        val tab = xorTable(kb)
        return ByteArray(size) { tab[this[it].toInt() and 0xFF] }
    }

    /** 生成 lib.so 的解密主密钥 */
    fun idbfj(
        soKeyFull: String,
        versionName: String,
        packageName: String,
        label: String,
        versionCode: Any,
        dexKey: Any,
        userEnc: String = "",
        ver: String
    ): ByteArray {
        val s = soKeyFull + versionName + packageName + label + versionCode.toString() +
                dexKey.toString() + userEnc
        val k1b = s.toByteArray(Charsets.UTF_8)
        val total = k1b.size + k1b.sumOf { it.s8() } + k1b.last().s8() * k1b.first().s8()

        // ★ 必须严格模拟 Python 的 c_mod：
        //   c_div = int(a/b) 是向零截断，total 为负时余数也是负数。
        //   Python 中 params[-1] 表示最后一个元素（dexKey），
        //   而 Kotlin 直接索引负数会抛异常，被上层当成"未命中"，
        //   于是所有引擎全部失败——这正是"参数正确却解不开"的根本原因。
        val rem = total - (total / 6) * 6

        val params = listOf(
            versionName, packageName, label, versionCode.toString(),
            soKeyFull, dexKey.toString()
        )
        val idx = if (rem < 0) params.size + rem else rem
        return slky(k1b, params[idx].toByteArray(Charsets.UTF_8), ver)
    }

    fun k2x(k2: ByteArray, ver: String): ByteArray {
        val kx = VERSIONS[ver]?.kXor?.cutAtNul() ?: return k2
        return xorCycle(k2, kx)
    }

    data class DecryptedLib(val plain: ByteArray, val uk: ByteArray, val k2x: ByteArray)

    /** 解开 assets/lib.so 第一层 */
    fun decryptLibSo(
        enc: ByteArray,
        soKeyFull: String,
        versionName: String,
        packageName: String,
        label: String,
        versionCode: Any,
        dexKey: Any,
        sig: ByteArray?,
        userEnc: String = "",
        ver: String
    ): DecryptedLib {
        val uk = idbfj(soKeyFull, versionName, packageName, label, versionCode, dexKey, userEnc, ver)
        val k1 = if (sig == null) slky(uk, uk, ver) else slky(sig, uk, ver)
        val k2 = slky(uk, k1, ver)
        val k2xx = k2x(k2, ver)
        val plain = xorCycle(aesDecrypt(enc, k2xx), k2xx)
        return DecryptedLib(plain, uk, k2xx)
    }

    // ================= 单文件提取 =================

    /**
     * 从解开的 cache 中按文件名定位并解密单个文件。
     *
     * 结构：k3(16B) + AES密文 + k4(16B)
     */
    fun extractFile(
        cache: ByteArray,
        fileName: String,
        soKeyFull: String,
        dexKeyStr: String,
        ver: String
    ): ByteArray? {
        val fn = fileName.toByteArray(Charsets.UTF_8)
        val k3 = slky(fn, (soKeyFull + dexKeyStr).toByteArray(Charsets.UTF_8), ver)

        val pos = indexOf(cache, k3)
        if (pos < 0) return null

        val k4 = slky(fn, (dexKeyStr + soKeyFull).toByteArray(Charsets.UTF_8), ver)
        val end = indexOf(cache, k4, pos + 16)
        if (end < 0) return null

        val fk = slky(fn + (soKeyFull + dexKeyStr).toByteArray(Charsets.UTF_8), fn, ver)
        val fkx = k2x(fk, ver)
        val cipherText = cache.copyOfRange(pos + 16, end)
        return xorCycle(aesDecrypt(cipherText, fkx), fkx)
    }

    /** 查找子数组位置 */
    fun indexOf(haystack: ByteArray, needle: ByteArray, from: Int = 0): Int {
        if (needle.isEmpty()) return -1
        val limit = haystack.size - needle.size
        outer@ for (i in from..limit) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    // ================= V4 =================

    const val V4_VERIFY = "=/eyVRDWJWJF4zIwoyZyZPfQ=="
    const val V4_J3 = "mmpygs93"
    const val V4_XY1 = "ysiapp"
    const val V4_XY2 = "iapp"

    /** V4 第一层解密 */
    fun v4Decrypt(
        enc: String,
        soKey: String,
        dexKey: Any,
        appKey: String,
        signMd5: String?
    ): ByteArray {
        val signKey = if (!signMd5.isNullOrBlank()) md5Hex(signMd5 + V4_J3 + soKey) else "null"
        val libKey = md5Hex(dexKey.toString() + soKey + appKey + signKey).substring(16, 32)
        val raw = android.util.Base64.decode(enc.replace(Regex("\\s+"), ""), android.util.Base64.DEFAULT)
        return aesDecrypt(raw, libKey.toByteArray(Charsets.UTF_8))
    }

    fun b64(s: String): String =
        android.util.Base64.encodeToString(s.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)

    fun b64Bytes(b: ByteArray): String =
        android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP)

    fun b64Decode(s: String): ByteArray? = runCatching {
        android.util.Base64.decode(s, android.util.Base64.DEFAULT)
    }.getOrNull()
}
