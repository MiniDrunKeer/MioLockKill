package roro.stellar.manager.adb

import android.content.SharedPreferences
import android.util.Base64
import androidx.core.content.edit
import java.nio.charset.Charset

// ADB 私钥的持久化接口。
interface AdbKeyStore {

    fun put(bytes: ByteArray)

    fun get(): ByteArray?

    fun clear() {}
}

// 把私钥用 Base64 存进 SharedPreferences。
class PreferenceAdbKeyStore(private val preference: SharedPreferences) : AdbKeyStore {

    private val preferenceKey = "adbkey"

    override fun put(bytes: ByteArray) {
        val encoded = Base64.encode(bytes, Base64.NO_WRAP)
        preference.edit {
            putString(preferenceKey, String(encoded, Charset.defaultCharset()))
        }
    }

    override fun get(): ByteArray? {
        if (!preference.contains(preferenceKey)) return null
        val text = preference.getString(preferenceKey, null) ?: return null
        return Base64.decode(text, Base64.NO_WRAP)
    }

    override fun clear() {
        preference.edit {
            remove(preferenceKey)
        }
    }
}
