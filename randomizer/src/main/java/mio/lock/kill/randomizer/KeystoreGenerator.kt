package mio.lock.kill.randomizer

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Date

/**
 * 自签名密钥生成
 *
 * 用 BouncyCastle 在内存里生成 RSA 2048 + 自签证书
 * 不依赖 keytool 命令 Android 上没有这玩意
 */
object KeystoreGenerator {

    private val random = SecureRandom()

    data class InMemory(
        val keystore: File,
        val alias: String,
        val password: String
    )

    /**
     * 生成一个全新的密钥对 直接落成 p12 文件
     */
    fun generateFile(
        target: File,
        alias: String,
        storePass: String,
        keyPass: String,
        commonName: String = "Package Randomizer"
    ): File {
        val pair = createKeyPair()
        val cert = createCertificate(pair, commonName)

        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        ks.setKeyEntry(alias, pair.private, keyPass.toCharArray(), arrayOf(cert))
        target.parentFile?.mkdirs()
        target.outputStream().use { ks.store(it, storePass.toCharArray()) }
        return target
    }

    /**
     * 生成一次性密钥 写到临时文件后返回
     * 随机签名模式下每次调用都不同
     */
    fun generateInMemory(): InMemory {
        val pair = createKeyPair()
        val cert = createCertificate(pair, randomName())

        val alias = "rnd_" + System.nanoTime()
        val pass = BigInteger(64, random).toString(16)
        val file = File.createTempFile("sign_", ".p12")
        file.deleteOnExit()

        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        ks.setKeyEntry(alias, pair.private, pass.toCharArray(), arrayOf(cert))
        file.outputStream().use { ks.store(it, pass.toCharArray()) }

        return InMemory(file, alias, pass)
    }

    private fun createKeyPair(): KeyPair {
        val gen = KeyPairGenerator.getInstance("RSA")
        gen.initialize(2048, random)
        return gen.generateKeyPair()
    }

    private fun createCertificate(pair: KeyPair, cn: String): java.security.cert.X509Certificate {
        val subject = X500Name("CN=$cn, OU=Random, O=Random, C=CN")
        val notBefore = Date(System.currentTimeMillis() - 24L * 3600 * 1000)
        val notAfter = Date(System.currentTimeMillis() + 3650L * 24 * 3600 * 1000)

        val builder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger(64, random),
            notBefore,
            notAfter,
            subject,
            pair.public
        )

        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .build(pair.private)

        return JcaX509CertificateConverter().getCertificate(builder.build(signer))
    }

    private fun randomName(): String = buildString {
        repeat(8) { append(('a' + random.nextInt(26))) }
    }
}
