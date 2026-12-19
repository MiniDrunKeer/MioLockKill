package mio.lock.kill.core.iapp

/**
 * 调试入口：可以在设备上用 app_process 直接跑，验证算法正确性。
 * 不会被打包进正式流程，仅作为排查工具。
 */
object IappDebugRunner {

    @JvmStatic
    fun main(args: Array<String>) {
        val apkPath = args.getOrNull(0) ?: run {
            println("用法: apk路径 [label] [versionName] [package] [versionCode] [sokey] [dexKey]")
            return
        }
        println("=== 解析 APK: $apkPath ===")
        val ex = IappApkParser.parse(apkPath)
        println("label=${ex.label}")
        println("versionName=${ex.versionName}")
        println("package=${ex.packageName}")
        println("versionCode=${ex.versionCode}")
        println("sokey=${ex.soKey}")
        println("dexKey=${ex.dexKey} (0x${ex.dexKey?.toString(16)})")
        println("engine=${ex.version}")
        println("hasSignature=${ex.hasSignature}")
        println("signatureDer=${ex.signatureDer?.size} bytes md5=${ex.signatureDer?.let { IappCrypto.md5Hex(it) }}")
        println("enc=${ex.enc?.size} bytes")
        println("errors=${ex.errors}")

        val label = args.getOrNull(1) ?: ex.label ?: return
        val versionName = args.getOrNull(2) ?: ex.versionName ?: return
        val pkg = args.getOrNull(3) ?: ex.packageName ?: return
        val vc = args.getOrNull(4)?.toIntOrNull() ?: ex.versionCode ?: return
        val soKey = args.getOrNull(5) ?: ex.soKey ?: return
        val dk = args.getOrNull(6)?.let {
            if (it.startsWith("0x")) it.substring(2).toLong(16).toInt() else it.toInt()
        } ?: ex.dexKey ?: return

        val soKeyFull = if (soKey.endsWith(IappCrypto.SUFFIX)) soKey else soKey + IappCrypto.SUFFIX
        val dkStr = dk.toString()
        val enc = ex.enc ?: return

        println("\n=== 尝试各引擎 ===")
        for (ver in IappCrypto.DETECT_ORDER) {
            for (sig in listOf(ex.signatureDer, null)) {
                val tag = "${ver}/${if (sig == null) "无签名" else "带签名"}"
                val plain = try {
                    IappCrypto.decryptLibSo(
                        enc, soKeyFull, versionName, pkg, label, vc, dk, sig, "", ver
                    ).plain
                } catch (e: Throwable) {
                    println("  [$tag] 异常 ${e.javaClass.simpleName}: ${e.message}")
                    continue
                }
                val sk = (soKeyFull + dkStr).toByteArray(Charsets.UTF_8)
                val hits = IappCrypto.FILTER_FILES.filter { name ->
                    val k3 = IappCrypto.slky(name.toByteArray(Charsets.UTF_8), sk, ver)
                    IappCrypto.indexOf(plain, k3) >= 0
                }
                println("  [$tag] 解出 ${plain.size} 字节, k3命中=$hits")
                if (hits.isNotEmpty()) {
                    println("  >>> 命中引擎 $ver")
                    // 试着提取第一个文件
                    val content = IappCrypto.extractFile(plain, hits.first(), soKeyFull, dkStr, ver)
                    println("  extractFile(${hits.first()}) = ${content?.size} 字节")
                    if (content != null) {
                        println("  前 200 字节: ${String(content, 0, minOf(200, content.size))}")
                    }
                    return
                }
            }
        }
        println("=== 全部未命中 ===")
    }
}
