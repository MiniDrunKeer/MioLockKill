package mio.lock.kill.core.scan

import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 病毒库 AES 解密工具。
 * 与服务端后台保持完全一致：
 *   KEY = "MioVirusLib2026X"
 *   IV  = "MioBdHtKey2026IV"
 *   TRANSFORMATION = "AES/CBC/PKCS5Padding"
 *
 * 注意：KEY 和 IV 必须是 16 字节。
 */
object AESUtil {

    private const val KEY = "MioVirusLib2026X"
    private const val IV = "MioBdHtKey2026IV"
    private const val TRANSFORMATION = "AES/CBC/PKCS5Padding"

    fun decrypt(encryptedBase64: String?): String {
        if (encryptedBase64.isNullOrBlank()) return ""
        val keySpec = SecretKeySpec(KEY.toByteArray(Charsets.UTF_8), "AES")
        val ivSpec = IvParameterSpec(IV.toByteArray(Charsets.UTF_8))

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)

        val decoded = Base64.decode(encryptedBase64, Base64.DEFAULT)
        return String(cipher.doFinal(decoded), Charsets.UTF_8)
    }

    fun encrypt(plainText: String?): String {
        val text = plainText ?: ""
        val keySpec = SecretKeySpec(KEY.toByteArray(Charsets.UTF_8), "AES")
        val ivSpec = IvParameterSpec(IV.toByteArray(Charsets.UTF_8))

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec)

        val result = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(result, Base64.NO_WRAP)
    }
}