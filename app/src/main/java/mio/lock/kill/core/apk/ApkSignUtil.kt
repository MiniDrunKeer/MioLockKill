package mio.lock.kill.core.apk

import android.content.Context
import com.android.apksig.ApkSigner
import mio.lock.kill.ui.common.viewmodel.log.Log
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate

object ApkSignUtil {

    private const val TAG = "ApkSignUtil"

    private const val DEFAULT_KEYSTORE_NAME = "Mio1314520.p12"
    private const val DEFAULT_STORE_PASS = "Mio1314520"
    private const val DEFAULT_KEY_PASS = "Mio1314520"
    private const val DEFAULT_ALIAS = "mio1314520"

    interface SignProgressCallback {
        fun onProgress(progress: Int, message: String)
    }

    @JvmStatic
    fun signApk(context: Context, inputApk: File): File {
        return signApk(context, inputApk, null)
    }

    @JvmStatic
    fun signApk(
        context: Context,
        inputApk: File,
        callback: SignProgressCallback?
    ): File {
        Log.d(TAG, "========== 开始 APK 签名 ==========")
        Log.d(TAG, "输入 APK: ${inputApk.absolutePath}, size=${inputApk.length()}")

        requireNotNull(context) { "Context 为空" }
        require(inputApk.exists()) { "APK 文件不存在" }

        val outputApk = File(
            inputApk.parentFile,
            inputApk.name.replace(".apk", "") + "_sign.apk"
        )

        callback?.onProgress(10, "正在提取签名证书...")
        val keystoreFile = extractAssetKeystore(context)
        Log.i(TAG, "[1] keystore: ${keystoreFile.absolutePath}, size=${keystoreFile.length()}")

        try {
            callback?.onProgress(20, "正在加载密钥库...")
            val keystore = loadKeystore(keystoreFile)
            Log.i(TAG, "[2] keystore 加载成功, type=${keystore.type}, size=${keystore.size()}")

            callback?.onProgress(30, "正在读取私钥...")
            val privateKey = keystore.getKey(DEFAULT_ALIAS, DEFAULT_KEY_PASS.toCharArray()) as PrivateKey
            Log.i(TAG, "[3] 私钥读取成功: ${privateKey.algorithm}")

            val certChain = keystore.getCertificateChain(DEFAULT_ALIAS)
                .map { it as X509Certificate }
            Log.i(TAG, "[4] 证书链长度: ${certChain.size}")
            certChain.forEachIndexed { i, cert ->
                Log.i(TAG, "[4] 证书 #$i subject=${cert.subjectDN}")
            }

            callback?.onProgress(50, "正在构造签名配置...")
            val signerConfig = ApkSigner.SignerConfig.Builder(
                DEFAULT_ALIAS,
                privateKey,
                certChain
            ).build()

            callback?.onProgress(70, "正在签名...")
            val signer = ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(inputApk)
                .setOutputApk(outputApk)
                .setV1SigningEnabled(false)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(true)
                .setV4SigningEnabled(false)
                .build()

            signer.sign()

            callback?.onProgress(100, "签名完成！")
            Log.i(TAG, "[7] 签名成功: ${outputApk.absolutePath}, size=${outputApk.length()}")
            return outputApk

        } catch (e: Throwable) {
            Log.e(TAG, "签名失败: ${e.javaClass.name}: ${e.message}")
            Log.e(TAG, "堆栈:\n${e.stackTraceToString()}")
            throw e
        } finally {
            keystoreFile.delete()
        }
    }

    private fun extractAssetKeystore(context: Context): File {
        val outFile = File(context.cacheDir, DEFAULT_KEYSTORE_NAME)
        if (outFile.exists()) outFile.delete()

        context.assets.open(DEFAULT_KEYSTORE_NAME).use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output, 8192)
                output.flush()
            }
        }

        require(outFile.exists() && outFile.length() > 0) { "签名证书解压失败" }
        return outFile
    }

    private fun loadKeystore(file: File): KeyStore {
        Log.i(TAG, "keystore 文件大小: ${file.length()}")

        val bcProvider = org.bouncycastle.jce.provider.BouncyCastleProvider()
        Log.i(TAG, "完整 BC provider: ${bcProvider.javaClass.name}")
        Log.i(TAG, "BC 支持 PKCS12: ${bcProvider.getService("KeyStore", "PKCS12") != null}")

        val ks = try {
            KeyStore.getInstance("PKCS12", bcProvider).also {
                it.load(file.inputStream(), DEFAULT_STORE_PASS.toCharArray())
            }
        } catch (e: Throwable) {
            Log.w(TAG, "BC PKCS12 加载失败: ${e.javaClass.simpleName}: ${e.message}，回退系统")
            KeyStore.getInstance("PKCS12").also {
                it.load(file.inputStream(), DEFAULT_STORE_PASS.toCharArray())
            }
        }

        Log.i(TAG, "✓ keystore 加载成功, type=${ks.type}, size=${ks.size()}")
        return ks
    }
}