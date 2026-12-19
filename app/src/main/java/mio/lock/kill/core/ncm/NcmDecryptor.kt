package mio.lock.kill.core.ncm

import java.io.File
import java.io.RandomAccessFile

/**
 * NCM 文件解密。
 *
 * 算法移植自 taurusxin/ncmdump（https://github.com/taurusxin/ncmdump），
 * 仅供学习参考，禁止用于非法用途。
 *
 * NCM 结构：
 *   "CTENFDAM"(8) + 0x02 0x00 + keyLen(u32) + keyData(异或 0x64)
 *   + metaLen(u32) + metaData(异或 0x63) + crc32(4) + 1(imageVersion)
 *   + coverFrameLen(u32) + coverLen(u32) + coverData + 音频流
 */
object NcmDecryptor {

    private val CORE_KEY = byteArrayOf(
        0x68, 0x7A, 0x48, 0x52, 0x41, 0x6D, 0x73, 0x6F,
        0x35, 0x6B, 0x49, 0x6E, 0x62, 0x61, 0x78, 0x57
    )
    private val MODIFY_KEY = byteArrayOf(
        0x23, 0x31, 0x34, 0x6C, 0x6A, 0x6B, 0x5F, 0x21,
        0x5C, 0x5D, 0x26, 0x30, 0x55, 0x3C, 0x27, 0x28
    )

    private val PNG_MAGIC = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )

    /** 歌曲元信息 */
    data class Metadata(
        val name: String = "",
        val artist: String = "",
        val album: String = "",
        val bitrate: Int = 0,
        val duration: Int = 0,
        val format: String = ""
    )

    /** 解析结果 */
    data class NcmInfo(
        val metadata: Metadata?,
        val cover: ByteArray?,
        /** 音频在文件中的起始偏移 */
        val audioOffset: Long,
        /** 音频编码：mp3 / flac */
        val audioFormat: String,
        val keyBox: ByteArray
    )

    /** 判断是否为 NCM 文件 */
    fun isNcm(file: File): Boolean {
        if (!file.isFile || file.length() < 10) return false
        return runCatching {
            RandomAccessFile(file, "r").use { f ->
                val magic = ByteArray(8)
                f.readFully(magic)
                magic[0] == 'C'.code.toByte() && magic[1] == 'T'.code.toByte() &&
                        magic[2] == 'E'.code.toByte() && magic[3] == 'N'.code.toByte() &&
                        magic[4] == 'F'.code.toByte() && magic[5] == 'D'.code.toByte() &&
                        magic[6] == 'A'.code.toByte() && magic[7] == 'M'.code.toByte()
            }
        }.getOrDefault(false)
    }

    /**
     * 读取 NCM 头部：解析元数据、封面、密钥盒，并定位音频起点。
     */
    fun parse(file: File): NcmInfo {
        RandomAccessFile(file, "r").use { f ->
            val magic = ByteArray(8)
            f.readFully(magic)

            // 跳过 2 字节版本
            f.seek(8 + 2)

            // ---------- 密钥 ----------
            val keyLen = readU32(f)
            require(keyLen in 1..(f.length())) { "密钥长度异常：$keyLen" }
            val keyData = ByteArray(keyLen.toInt())
            f.readFully(keyData)
            for (i in keyData.indices) keyData[i] = (keyData[i].toInt() xor 0x64).toByte()

            val mKeyData = aesEcbDecrypt(CORE_KEY, keyData)
            require(mKeyData.size > 17) { "密钥数据过短" }
            val keyBox = buildKeyBox(mKeyData.copyOfRange(17, mKeyData.size))

            // ---------- 元数据 ----------
            var metadata: Metadata? = null
            val metaLen = readU32(f)
            if (metaLen > 0) {
                val modifyData = ByteArray(metaLen.toInt())
                f.readFully(modifyData)
                for (i in modifyData.indices) modifyData[i] = (modifyData[i].toInt() xor 0x63).toByte()

                // 前 22 字节是 "163 key(Don't modify):"
                if (modifyData.size > 22) {
                    val b64 = String(modifyData, 22, modifyData.size - 22, Charsets.ISO_8859_1)
                    val decoded = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                    val decrypted = aesEcbDecrypt(MODIFY_KEY, decoded)
                    // 前 6 字节是 "music:"
                    if (decrypted.size > 6) {
                        val json = String(decrypted, 6, decrypted.size - 6, Charsets.UTF_8)
                        metadata = parseMetadata(json)
                    }
                }
            }

            // ---------- 跳过 crc32 + imageVersion ----------
            f.seek(f.filePointer + 5)

            // ---------- 封面 ----------
            val coverFrameLen = readU32(f)
            val coverLen = readU32(f)
            var cover: ByteArray? = null
            if (coverLen > 0) {
                cover = ByteArray(coverLen.toInt())
                f.readFully(cover)
            }
            if (coverFrameLen >= coverLen) {
                f.seek(f.filePointer + (coverFrameLen - coverLen))
            }

            // ---------- 音频起点与格式 ----------
            val audioOffset = f.filePointer
            val head = ByteArray(4).also { f.readFully(it) }
            val format = if (head[0] == 'I'.code.toByte() &&
                head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()
            ) "mp3" else "flac"

            return NcmInfo(metadata, cover, audioOffset, format, keyBox)
        }
    }

    /**
     * 解密音频流并写出到指定文件。
     *
     * 核心是 RC4 变种：每字节与由 keyBox 递推出的密钥流异或。
     */
    fun decryptTo(
        src: File,
        dst: File,
        info: NcmInfo,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): Boolean {
        val keyBox = info.keyBox
        dst.parentFile?.mkdirs()

        RandomAccessFile(src, "r").use { input ->
            input.seek(info.audioOffset)
            val total = src.length() - info.audioOffset
            var done = 0L
            val buffer = ByteArray(0x8000)

            dst.outputStream().use { output ->
                while (true) {
                    if (isCancelled()) return false
                    val n = input.read(buffer)
                    if (n <= 0) break
                    for (i in 0 until n) {
                        val j = (i + 1) and 0xFF
                        val k1 = keyBox[j].toInt() and 0xFF
                        val k2 = keyBox[(k1 + j) and 0xFF].toInt() and 0xFF
                        val k3 = keyBox[(k2 + k1) and 0xFF].toInt() and 0xFF
                        buffer[i] = (buffer[i].toInt() xor k3).toByte()
                    }
                    output.write(buffer, 0, n)
                    done += n
                    onProgress(done, total)
                }
            }
        }
        return true
    }

    /** 一步完成：解密并命名 */
    fun dump(
        src: File,
        outDir: File,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): File? {
        val info = parse(src)
        val baseName = info.metadata?.name?.takeIf { it.isNotBlank() }
            ?: src.nameWithoutExtension
        // 与 NcmRepository.sanitizeName 保持一致，避免 `/` 等字符导致两处命名不一致
        val safeName = NcmRepository.sanitizeName(baseName)
        val out = File(outDir, "$safeName.${info.audioFormat}")

        // 目标已存在时直接复用，不重复解密、不生成 _1 副本
        if (out.exists() && out.length() > 1024) {
            return out
        }

        return if (decryptTo(src, out, info, onProgress, isCancelled)) {
            // 只输出音频文件本身；封面由 NcmRepository 缓存到应用私有目录，
            // 不污染用户的解密输出目录
            out
        } else null
    }

    // ================= 内部实现 =================

    private fun readU32(f: RandomAccessFile): Long {
        val b = ByteArray(4)
        f.readFully(b)
        return (b[0].toLong() and 0xFF) or
                ((b[1].toLong() and 0xFF) shl 8) or
                ((b[2].toLong() and 0xFF) shl 16) or
                ((b[3].toLong() and 0xFF) shl 24)
    }

    /** AES-128-ECB 解密（无填充，末块按 PKCS 风格截断） */
    private fun aesEcbDecrypt(key: ByteArray, src: ByteArray): ByteArray {
        if (src.isEmpty()) return ByteArray(0)
        val cipher = javax.crypto.Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(
            javax.crypto.Cipher.DECRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(key, "AES")
        )
        // 只取 16 的整数倍
        val blockLen = src.size / 16 * 16
        val out = cipher.doFinal(src, 0, blockLen)
        if (out.isEmpty()) return out
        val pad = out.last().toInt() and 0xFF
        return if (pad in 1..16 && pad <= out.size) {
            out.copyOfRange(0, out.size - pad)
        } else out
    }

    /** 构建 RC4 风格密钥盒 */
    private fun buildKeyBox(key: ByteArray): ByteArray {
        val box = ByteArray(256) { it.toByte() }
        var lastByte = 0
        var keyOffset = 0
        for (i in 0 until 256) {
            val swap = box[i].toInt() and 0xFF
            val c = (swap + lastByte + (key[keyOffset].toInt() and 0xFF)) and 0xFF
            keyOffset++
            if (keyOffset >= key.size) keyOffset = 0
            box[i] = box[c]
            box[c] = swap.toByte()
            lastByte = c
        }
        return box
    }

    private fun parseMetadata(json: String): Metadata = runCatching {
        val o = org.json.JSONObject(json)
        val artists = o.optJSONArray("artist")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val a = arr.optJSONArray(i)
                if (a != null && a.length() > 0) a.optString(0) else null
            }.joinToString("/")
        } ?: ""
        Metadata(
            name = o.optString("musicName", ""),
            artist = artists,
            album = o.optString("album", ""),
            bitrate = o.optInt("bitrate", 0),
            duration = o.optInt("duration", 0),
            format = o.optString("format", "")
        )
    }.getOrDefault(Metadata())
}
