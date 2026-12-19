package mio.lock.kill.core.virus

import android.util.Base64
import android.util.Log
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 病毒库内容解密。
 *
 * 与后台管理端使用同一套 AES-256-GCM 参数：
 * Base64( IV(12) + 密文 + Tag(16) )
 *
 * 客户端只解密，不加密。
 */
object VirusCrypto {

    private const val TAG = "VirusCrypto"

    /** 32 字节密钥，必须与 virusadmin 端一致 */
    private val KEY = byteArrayOf(
        0x4D, 0x69, 0x6F, 0x4C, 0x6F, 0x63, 0x6B, 0x4B,
        0x69, 0x6C, 0x6C, 0x32, 0x30, 0x32, 0x36, 0x56,
        0x69, 0x72, 0x75, 0x73, 0x44, 0x62, 0x53, 0x65,
        0x63, 0x72, 0x65, 0x74, 0x4B, 0x65, 0x79, 0x21
    )

    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val IV_LEN = 12
    private const val TAG_BITS = 128

    /** 解密。失败返回 null */
    fun decrypt(cipherText: String): String? {
        return runCatching {
            val raw = Base64.decode(cipherText.trim(), Base64.NO_WRAP)
            if (raw.size <= IV_LEN) return null

            val iv = raw.copyOfRange(0, IV_LEN)
            val body = raw.copyOfRange(IV_LEN, raw.size)

            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(KEY, "AES"),
                GCMParameterSpec(TAG_BITS, iv)
            )
            String(cipher.doFinal(body), Charsets.UTF_8)
        }.onFailure {
            Log.e(TAG, "解密失败", it)
        }.getOrNull()
    }

    /**
     * 把云端内容转成明文。
     *
     * 兼容旧版明文：看起来是 JSON 就直接返回。
     */
    fun toPlainText(content: String): String? {
        val t = content.trim()
        if (t.isEmpty()) return null
        if (t.startsWith("{") || t.startsWith("[")) return t
        return decrypt(t)
    }
}
