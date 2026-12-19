package mio.lock.kill.core.iapp

import java.io.File

/**
 * iApp 静态解密主流程。
 *
 * 与 Python 版对应的三个分支：
 *  1. 常规引擎（new / new2 / old / mete）：解开 assets/lib.so → 按文件名索引逐个提取
 *  2. V4 引擎：lib.so 是文本索引，token 分隔，按 md5 定位数据段
 *  3. 动态密钥库：从 so 中扫描密钥表，逐个组合尝试
 */
object IappDecryptor {

    /** 用户可编辑的参数 */
    data class Params(
        var label: String = "",
        var versionName: String = "",
        var packageName: String = "",
        var versionCode: Int = 0,
        var soKey: String = "",
        var dexKey: Int = 0,
        var version: String? = null,
        var hasSignature: Boolean = false,
        var signatureDer: ByteArray? = null,
        var v4SignMd5: String? = null
    )

    data class Result(
        val success: Boolean,
        val message: String,
        val version: String = "",
        val outDir: String = "",
        val files: Map<String, ByteArray> = emptyMap(),
        val unknownFiles: Int = 0
    )

    private const val EXCLUDE_MD5_1 = "46e0635c19ea515c9cae3f33805ee725"
    private const val EXCLUDE_MD5_2 = "f7452d701122289a7081067f6882c159"

    /**
     * 执行解密。
     *
     * @param onProgress 进度日志回调，界面实时显示
     */
    fun decrypt(
        apkPath: String,
        params: Params,
        enc: ByteArray?,
        soData: ByteArray?,
        outRoot: File,
        onProgress: (String) -> Unit
    ): Result {
        if (params.soKey.isBlank() || params.label.isBlank() ||
            params.versionName.isBlank() || params.packageName.isBlank()
        ) {
            return Result(false, "参数不完整，sokey / label / 版本名 / 包名 都必须填写")
        }
        val payload = enc ?: return Result(false, "读不到 assets/lib.so，APK 可能不完整")

        val outDir = File(outRoot, params.packageName)
        runCatching { outDir.mkdirs() }
        if (!outDir.isDirectory) return Result(false, "无法创建输出目录：${outDir.absolutePath}")

        // 参数回显，方便核对提取是否准确
        onProgress("参数：label=${params.label}")
        onProgress("参数：versionName=${params.versionName}")
        onProgress("参数：package=${params.packageName}")
        onProgress("参数：versionCode=${params.versionCode}")
        onProgress("参数：sokey=${params.soKey}")
        onProgress("参数：dexKey=${params.dexKey} (0x${params.dexKey.toString(16)})")
        onProgress("参数：引擎=${params.version ?: "未检测"}")
        onProgress("参数：签名校验=${if (params.hasSignature) "开启" else "关闭"}")
        onProgress("参数：证书=${params.signatureDer?.let { "${it.size} 字节, md5=${IappCrypto.md5Hex(it)}" } ?: "无"}")
        onProgress("载荷：${payload.size} 字节")

        val soKeyFull = if (params.soKey.endsWith(IappCrypto.SUFFIX)) {
            params.soKey
        } else {
            params.soKey + IappCrypto.SUFFIX
        }
        val dkStr = params.dexKey.toString()

        // ---------- V4 分支 ----------
        if (params.version == "v4") {
            return decryptV4(params, payload, outDir, onProgress)
        }

        // ---------- 常规分支：尝试各引擎 ----------
        val candidates = buildList {
            params.version?.takeIf { it in IappCrypto.VERSIONS && it != "v4" }?.let { add(it) }
            IappCrypto.DETECT_ORDER.forEach { if (it !in this) add(it) }
        }

        var cache: ByteArray? = null
        var usedVer = ""

        val sigVariants: List<ByteArray?> =
            if (params.signatureDer != null) listOf(params.signatureDer, null) else listOf(null)

        for (ver in candidates) {
            for (sig in sigVariants) {
                val plain = try {
                    IappCrypto.decryptLibSo(
                        payload, soKeyFull, params.versionName, params.packageName,
                        params.label, params.versionCode, params.dexKey, sig, "", ver
                    ).plain
                } catch (e: Throwable) {
                    onProgress("  [$ver/${if (sig == null) "无签名" else "带签名"}] 解密异常：${e.javaClass.simpleName}: ${e.message}")
                    continue
                }

                val k3Hit = run {
                    val sk = (soKeyFull + dkStr).toByteArray(Charsets.UTF_8)
                    val hit = IappCrypto.FILTER_FILES.firstOrNull { name ->
                        IappCrypto.indexOf(
                            plain,
                            IappCrypto.slky(name.toByteArray(Charsets.UTF_8), sk, ver)
                        ) >= 0
                    }
                    hit
                }
                if (k3Hit != null) {
                    onProgress("  [$ver] 命中（$k3Hit）")
                    cache = plain
                    usedVer = ver
                    break
                } else {
                    onProgress("  [$ver] 未命中（解出 ${plain.size} 字节，k3 索引不存在）")
                }
            }
            if (cache != null) break
        }

        // 动态密钥库兜底：从 so 中扫描高熵密钥表，逐个组合尝试
        if (cache == null && soData != null) {
            onProgress("常规引擎未命中，尝试动态密钥库…")
            val dynKeys = IappSoScanner.dynamicKeys(soData)
            if (dynKeys != null) {
                val (ksList, kxList) = dynKeys
                outer@ for (ks in ksList) {
                    for (kx in kxList) {
                        val tag = "__dyn__"
                        IappCrypto.registerDynamicVersion(tag, ks, kx)
                        val plain = runCatching {
                            IappCrypto.decryptLibSo(
                                payload, soKeyFull, params.versionName, params.packageName,
                                params.label, params.versionCode, params.dexKey, null, "", tag
                            ).plain
                        }.getOrNull() ?: continue
                        if (verify(plain, soKeyFull, dkStr, tag)) {
                            cache = plain
                            usedVer = tag
                            onProgress("命中动态密钥库")
                            break@outer
                        }
                    }
                }
            }
        }

        val plain = cache ?: return Result(
            false,
            "所有引擎与签名组合都无法解密。请确认 sokey、DexKey、版本号是否正确，或该 APK 的签名校验需要手动提供证书"
        )
        if (usedVer.isEmpty()) usedVer = params.version ?: "old"

        onProgress("第一层解密成功（引擎：$usedVer）")
        val files = extractAll(plain, soKeyFull, dkStr, outDir, usedVer, onProgress)
        if (files.isEmpty()) {
            return Result(false, "解密成功但未提取到任何文件，可能文件索引不匹配")
        }
        onProgress("完成，共 ${files.size} 个文件 → ${outDir.absolutePath}")
        return Result(true, "解密完成", usedVer, outDir.absolutePath, files)
    }

    /**
     * 用已知文件名验证密钥是否正确。
     *
     * ★ 注意：这里必须和 Python 版保持一致——只判断
     *   `slky(文件名, sokey+dkstr, ver)` 这 16 字节是否出现在 cache 中，
     *   不能去做完整 extractFile（那还需要找 k4、做 AES 解密，
     *   任何一步失败都会把正确的密钥误判成错误，导致全部候选被否掉）。
     */
    private fun verify(plain: ByteArray, soKeyFull: String, dkStr: String, ver: String): Boolean {
        val sk = (soKeyFull + dkStr).toByteArray(Charsets.UTF_8)
        return IappCrypto.FILTER_FILES.any { name ->
            val k3 = IappCrypto.slky(name.toByteArray(Charsets.UTF_8), sk, ver)
            IappCrypto.indexOf(plain, k3) >= 0
        }
    }

    /**
     * 动态密钥库：从 so 的只读数据段扫描高熵密钥表，交给调用方逐个组合尝试。
     */
    // ================= 常规引擎：遍历提取 =================

    private fun extractAll(
        cache: ByteArray,
        soKeyFull: String,
        dkStr: String,
        outDir: File,
        ver: String,
        onProgress: (String) -> Unit
    ): Map<String, ByteArray> {
        // 预建 16 字节索引，快速判断某个文件名是否存在
        val k3Set = HashSet<ByteArrayKey>()
        var i = 0
        while (i + 16 <= cache.size) {
            k3Set.add(ByteArrayKey(cache.copyOfRange(i, i + 16)))
            i++
        }

        val k3Cache = HashMap<String, ByteArray>()
        val sk = (soKeyFull + dkStr).toByteArray(Charsets.UTF_8)

        fun fastExtract(name: String): ByteArray? {
            val k3 = k3Cache.getOrPut(name) {
                IappCrypto.slky(name.toByteArray(Charsets.UTF_8), sk, ver)
            }
            if (!k3Set.contains(ByteArrayKey(k3))) return null
            return IappCrypto.extractFile(cache, name, soKeyFull, dkStr, ver)
        }

        val extracted = LinkedHashMap<String, ByteArray>()
        val seen = HashSet<String>()
        val queue = ArrayDeque<String>()

        for (seed in listOf("mian.iyu")) {
            if (!seen.add(seed)) continue
            val c = fastExtract(seed)
            if (c != null && c.isNotEmpty()) {
                extracted[seed] = c
                queue.add(seed)
            }
        }

        // 沿引用关系广度优先展开
        while (queue.isNotEmpty()) {
            val fn = queue.removeFirst()
            for (ref in IappRefScan.parseReferences(extracted[fn]!!)) {
                if (!seen.add(ref)) continue
                val c = fastExtract(ref)
                if (c != null && c.isNotEmpty()) {
                    extracted[ref] = c
                    queue.add(ref)
                }
            }
            if (extracted.size > 5000) break
        }

        // 多轮补充，处理相互引用
        repeat(5) {
            var changed = false
            for (fn in extracted.keys.toList()) {
                for (ref in IappRefScan.parseReferences(extracted[fn]!!)) {
                    if (extracted.containsKey(ref)) continue
                    val c = fastExtract(ref) ?: continue
                    if (c.isNotEmpty()) {
                        extracted[ref] = c
                        changed = true
                    }
                }
            }
            return@repeat
        }

        // 写盘
        var written = 0
        for ((name, content) in extracted) {
            val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            runCatching {
                File(outDir, safe).writeBytes(content)
                written++
            }
        }
        onProgress("已写出 $written 个文件")
        return extracted
    }

    // ================= V4 引擎 =================

    private fun decryptV4(
        params: Params,
        payload: ByteArray,
        outDir: File,
        onProgress: (String) -> Unit
    ): Result {
        val appKey = IappCrypto.md5Hex(
            params.label + params.versionName + params.packageName + params.versionCode
        )
        onProgress("appKey = $appKey")

        val encStr = String(payload, Charsets.ISO_8859_1)
        val cache = runCatching {
            IappCrypto.v4Decrypt(encStr, params.soKey, params.dexKey, appKey, params.v4SignMd5)
        }.getOrElse {
            return Result(false, "V4 第一层解密失败：${it.message}")
        }

        if (!String(cache, Charsets.ISO_8859_1).contains(IappCrypto.V4_VERIFY)) {
            return Result(false, "V4 验证标记未命中，请检查签名 MD5 或参数是否正确")
        }
        onProgress("V4 第一层解密成功（${cache.size} 字节）")

        val (decrypted, nameMap) = v4ExtractAll(cache, params.soKey, outDir, onProgress)
        if (decrypted.isEmpty()) return Result(false, "V4 未提取到任何文件")

        var unknown = 0
        val named = HashMap<String, ByteArray>()
        for ((key, content) in decrypted) {
            val name = nameMap[key]
            if (name != null) {
                val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                runCatching { File(outDir, safe).writeBytes(content) }
                named[name] = content
            } else {
                unknown++
                val unknownDir = File(outDir, "未识别文件").apply { mkdirs() }
                runCatching { File(unknownDir, "unknown_$key").writeBytes(content) }
            }
        }
        onProgress("V4 完成：识别 ${named.size} 个，未识别 $unknown 个")
        return Result(true, "解密完成", "v4", outDir.absolutePath, named, unknown)
    }

    private fun v4ExtractAll(
        cache: ByteArray,
        soKey: String,
        outDir: File,
        onProgress: (String) -> Unit
    ): Pair<Map<String, ByteArray>, Map<String, String>> {
        val text = String(cache, Charsets.ISO_8859_1)
        val vi = text.lastIndexOf(IappCrypto.V4_VERIFY)
        if (vi < 0) return emptyMap<String, ByteArray>() to emptyMap()

        // 索引：verify 标记之前，用 "=/" 分隔的 base64 串
        val index = ArrayList<String>()
        for (tok in text.substring(0, vi).split("=/")) {
            val padded = tok + "=".repeat((4 - tok.length % 4) % 4)
            val d = IappCrypto.b64Decode(padded) ?: continue
            val s = String(d, Charsets.UTF_8)
            if (s.isNotEmpty()) index.add(s)
        }
        onProgress("V4 索引 ${index.size} 条")

        // 数据段：以 md5 生成的 base64 作为起止标记
        val segments = HashMap<String, String>()
        for (i in index.indices) {
            val start = IappCrypto.b64(IappCrypto.md5Hex(soKey + IappCrypto.V4_XY1 + i))
            val end = IappCrypto.b64(IappCrypto.md5Hex(soKey + IappCrypto.V4_XY2 + i))
            val s = text.indexOf(start, vi)
            if (s < 0) continue
            val e = text.indexOf(end, s + start.length)
            if (e < 0) continue
            segments[index[i]] = text.substring(s + start.length, e)
        }
        onProgress("V4 数据段 ${segments.size} 个")

        val decrypted = HashMap<String, ByteArray>()
        for (i in index.indices) {
            val seg = segments[index[i]] ?: continue
            val sub2 = IappCrypto.md5Hex(soKey + IappCrypto.V4_XY1 + i)
            val fk = IappCrypto.md5Hex(soKey + sub2 + index[i]).substring(16, 32)
            val raw = IappCrypto.b64Decode(seg.replace(Regex("\\s+"), "")) ?: continue
            val plain = runCatching { IappCrypto.aesDecrypt(raw, fk.toByteArray(Charsets.UTF_8)) }.getOrNull()
            if (plain != null && plain.isNotEmpty()) {
                // key 与名字还原保持同一算法：md5(sokey + "ysiapp" + 文件名)
                decrypted[IappCrypto.md5Hex(soKey + IappCrypto.V4_XY1 + index[i])] = plain
            }
        }

        // 名字还原：md5(sokey + "ysiapp" + 文件名) 作为 key
        val nameMap = HashMap<String, String>()
        fun tryRestore(nameIn: String): Boolean {
            val base = nameIn.lowercase().replace('\\', '/')
            val cands = mutableListOf(base)
            if (!base.substringAfterLast('/').contains('.')) {
                IappCrypto.ALL_SUFFIXES.forEach { cands.add(base + it) }
            }
            for (c in cands) {
                val k = IappCrypto.md5Hex(soKey + IappCrypto.V4_XY1 + c)
                if (decrypted.containsKey(k) && !nameMap.containsKey(k)) {
                    nameMap[k] = c
                    return true
                }
            }
            return false
        }

        listOf("import.mjs", "import.mlua", "mian.iyu").forEach { tryRestore(it) }

        val analyzed = HashSet<String>()
        repeat(8) {
            var changed = false
            for (k in decrypted.keys.toList()) {
                if (!analyzed.add(k)) continue
                for (r in IappRefScan.parseReferences(decrypted[k]!!)) {
                    if (tryRestore(r)) changed = true
                }
            }
            return@repeat
        }

        // 用文件内容里的 token 再猜一轮
        val tokens = HashSet<String>()
        for (c in decrypted.values) {
            val t = String(c, Charsets.UTF_8)
            Regex("[A-Za-z0-9_\\-\\u4e00-\\u9fa5]{1,40}").findAll(t).forEach { tokens.add(it.value) }
            Regex("[\"']([^\"']{1,60})[\"']").findAll(t).forEach { tokens.add(it.groupValues[1]) }
        }
        tokens.forEach { tryRestore(it) }

        return decrypted to nameMap
    }

    /** 用于 HashSet 快速比较 byte[] */
    private class ByteArrayKey(val bytes: ByteArray) {
        private val hash = bytes.contentHashCode()
        override fun hashCode() = hash
        override fun equals(other: Any?) =
            other is ByteArrayKey && bytes.contentEquals(other.bytes)
    }
}
