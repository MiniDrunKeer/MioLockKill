package mio.lock.kill.randomizer

import android.content.Context
import java.io.File

// 包名随机化入口。
// 把任意 APK 改成随机包名，也可以只改应用名。
object Randomizer {

    // 签名模式
    enum class SignMode {
        // 固定调试密钥，多次改包可以互相覆盖安装
        DEBUG,

        // 每次重新生成密钥，签名完全随机
        RANDOM
    }

    data class Result(
        val apk: File,
        val packageName: String,
        val appName: String,
        val signedWithRandomKey: Boolean
    )

    // 随机化一个 APK。
    // source 是原始 APK，newPackage 传 null 则自动生成，
    // newAppName 传 null 则自动生成，signMode 决定签名方式。
    fun process(
        context: Context,
        source: File,
        newPackage: String? = null,
        newAppName: String? = null,
        signMode: SignMode = SignMode.DEBUG,
        onProgress: (Int, String) -> Unit = { _, _ -> }
    ): Result {
        require(source.exists()) { "APK 不存在：${source.absolutePath}" }

        val target = newPackage ?: RandomNames.packageName()
        require(PackageNameValidator.isValid(target)) { "包名不合法：$target" }

        // 应用名：传 null 时由 ApkModifier 生成随机名，
        // 并且现在是真的写进 android:label，桌面会跟着变。
        val targetAppName = newAppName ?: RandomNames.appName()

        onProgress(2, "改包名")
        val modified = ApkModifier.createModifiedApk(
            context,
            source.absolutePath,
            context.packageName,
            target,
            targetAppName,
            ApkModifier.ProgressCallback { p, msg -> onProgress(p.coerceIn(0, 85), msg) }
        )

        onProgress(88, "准备签名")
        val material = SignKeys.obtain(
            File(context.filesDir, "signkeys"),
            signMode == SignMode.RANDOM
        )

        onProgress(90, "签名")
        val signed = File(modified.parentFile, "signed_${System.currentTimeMillis()}.apk")
        ApkSigner2.sign(modified, signed, material)

        modified.delete()
        onProgress(100, "完成")

        return Result(
            apk = signed,
            packageName = target,
            appName = targetAppName,
            signedWithRandomKey = signMode == SignMode.RANDOM
        )
    }

    // 生成随机包名
    fun randomPackage(): String = RandomNames.packageName()

    // 生成随机应用名
    fun randomAppName(): String = RandomNames.appName()
}
