package mio.lock.kill.randomizer

import java.io.File
import java.io.FileInputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate

// 签名材料。
// 两种模式：调试密钥首次生成后复用，保证多次改包能互相覆盖安装；
// 随机密钥每次重新生成，签名完全不同。
object SignKeys {

    const val ALIAS = "pkgrandomizer"
    const val PASS = "pkgrandomizer"

    /**
     * 签名材料。
     *
     * alias 必须跟着材料一起走：
     * 之前 ApkSigner2 用的是写死的常量别名，而随机签名模式下
     * KeystoreGenerator 每次都会生成一个 "rnd_<nanoTime>" 的新别名，
     * 两边对不上，apksigner 就会抛
     *   "Failed to sign using signer "..."
     * —— 这正是随机包签名失败的原因。
     */
    data class Material(
        val alias: String,
        val privateKey: PrivateKey,
        val certificates: List<X509Certificate>
    )

    /** 拿到签名材料。random 为 true 时每次都生成新密钥，不落盘 */
    fun obtain(storeDir: File, random: Boolean): Material {
        if (random) {
            val pair = KeystoreGenerator.generateInMemory()
            return load(pair.keystore, pair.alias, pair.password, pair.password)
        }

        storeDir.mkdirs()
        val file = File(storeDir, "debug.p12")
        if (!file.exists()) {
            KeystoreGenerator.generateFile(file, ALIAS, PASS, PASS)
        }
        return load(file, ALIAS, PASS, PASS)
    }

    fun load(keystore: File, alias: String, storePass: String, keyPass: String): Material {
        require(keystore.exists()) { "keystore 不存在：${keystore.absolutePath}" }
        val ks = KeyStore.getInstance("PKCS12")
        FileInputStream(keystore).use { ks.load(it, storePass.toCharArray()) }

        // 传进来的别名不一定对得上（有的 p12 里面是别的名字），
        // 找不到就退回到第一个带私钥的条目，别直接失败。
        val resolved = when {
            ks.containsAlias(alias) -> alias
            else -> ks.aliases().toList().firstOrNull {
                ks.getKey(it, keyPass.toCharArray()) is PrivateKey
            } ?: throw IllegalStateException("keystore 里没有可用的私钥条目")
        }

        val key = ks.getKey(resolved, keyPass.toCharArray()) as? PrivateKey
            ?: throw IllegalStateException("别名 $resolved 不是私钥")
        val chain = ks.getCertificateChain(resolved)
            ?: throw IllegalStateException("别名 $resolved 没有证书链")

        return Material(resolved, key, chain.map { it as X509Certificate })
    }
}
