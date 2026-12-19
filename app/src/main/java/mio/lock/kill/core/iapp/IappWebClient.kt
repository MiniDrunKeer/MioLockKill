package mio.lock.kill.core.iapp

import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * iApp 在线解密服务客户端。
 *
 * 服务提供方：（开源版本不包含后台）
 * 接口文档：（已移除）
 *
 * 说明：本地纯 Kotlin 实现无法覆盖所有动态加密变体
 * （密钥在 so 的 burden 函数中运行时组装，需要完整的 ARM64 反汇编），
 * 因此改为调用该公开服务完成解密，本地只负责参数提取与文件组织。
 */
object IappWebClient {

    private const val TAG = "IappWeb"

    /** 服务基准地址 */
    // 开源版本不包含后台
    const val BASE_URL = ""

    /** 文档地址，界面上标注来源用 */
    const val API_DOC_URL = ""

    private const val TIMEOUT_MS = 180_000

    // ================= 数据结构 =================

    data class ExtractedParams(
        val packageName: String?,
        val versionName: String?,
        val versionCode: String?,
        val appName: String?,
        val sok: String?,
        val dek: String?,
        val signKey: String?,
        val signB64: String?,
        val detectedMode: String?,
        val libSoBase64: String?,
        val nativeSoBase64: String?,
        val nativeSoName: String?
    )

    data class FileEntry(val name: String, val content: String)

    data class FailedEntry(val name: String, val error: String)

    data class DecryptResult(
        val ok: Boolean,
        val message: String,
        val entryFile: String? = null,
        val files: List<FileEntry> = emptyList(),
        val failed: List<FailedEntry> = emptyList(),
        val strategy: Map<String, String> = emptyMap(),
        val cacheHit: Boolean = false
    )

    // ================= 接口实现 =================

    /**
     * 从 APK 提取参数（服务端 /extract_apk）。
     * 服务端解析能力比本地完善，可正确识别 dynamic 加密库的 sok/dek。
     */
    fun extractApk(apkFile: File): Result<ExtractedParams> = runCatching {
        val boundary = "----MioBoundary${System.currentTimeMillis()}"
        val out = ByteArrayOutputStream()

        fun writeField(name: String, value: String) {
            out.write("--$boundary\r\n".toByteArray())
            out.write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray())
            out.write(value.toByteArray(Charsets.UTF_8))
            out.write("\r\n".toByteArray())
        }

        fun writeFile(name: String, file: File, mime: String) {
            out.write("--$boundary\r\n".toByteArray())
            out.write(
                ("Content-Disposition: form-data; name=\"$name\"; filename=\"${file.name}\"\r\n" +
                        "Content-Type: $mime\r\n\r\n").toByteArray()
            )
            out.write(file.readBytes())
            out.write("\r\n".toByteArray())
        }

        writeFile("apk", apkFile, "application/vnd.android.package-archive")
        out.write("--$boundary--\r\n".toByteArray())

        val resp = postMultipart("/extract_apk", out.toByteArray(), boundary)
        val json = JSONObject(resp)
        if (!json.optBoolean("ok")) {
            error(json.optString("error", "参数提取失败"))
        }
        val d = json.getJSONObject("data")
        ExtractedParams(
            packageName = d.optStringOrNull("package_name"),
            versionName = d.optStringOrNull("version_name"),
            versionCode = d.optStringOrNull("version_code"),
            appName = d.optStringOrNull("app_name"),
            sok = d.optStringOrNull("sok"),
            dek = d.optStringOrNull("dek"),
            signKey = d.optStringOrNull("sign_key"),
            signB64 = d.optStringOrNull("sign_b64"),
            detectedMode = d.optStringOrNull("detected_mode"),
            libSoBase64 = d.optStringOrNull("lib_so_base64"),
            nativeSoBase64 = d.optStringOrNull("native_so_base64"),
            nativeSoName = d.optStringOrNull("native_so_name")
        )
    }

    /**
     * 解密源码（服务端 /decrypt）。
     *
     * @param libSo        APK 中的 assets/lib.so
     * @param nativeSo     原生库 libygsiyu.so，用于密钥派生
     */
    fun decrypt(
        libSo: File,
        nativeSo: File?,
        packageName: String,
        versionName: String,
        versionCode: String,
        appName: String,
        dek: String,
        sok: String?,
        signKey: String?,
        signB64: String?,
        pwdKey: String?,
        mode: String = "auto",
        onProgress: (String) -> Unit = {}
    ): Result<DecryptResult> = runCatching {
        val boundary = "----MioBoundary${System.currentTimeMillis()}"
        // 开源版本不包含后台：没有地址直接报错，避免发无效请求
        if (BASE_URL.isBlank()) error("开源版本不包含后台服务")
        val out = ByteArrayOutputStream()

        fun field(name: String, value: String?) {
            if (value.isNullOrBlank()) return
            out.write("--$boundary\r\n".toByteArray())
            out.write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray())
            out.write(value.toByteArray(Charsets.UTF_8))
            out.write("\r\n".toByteArray())
        }

        fun filePart(name: String, file: File, mime: String) {
            out.write("--$boundary\r\n".toByteArray())
            out.write(
                ("Content-Disposition: form-data; name=\"$name\"; filename=\"${file.name}\"\r\n" +
                        "Content-Type: $mime\r\n\r\n").toByteArray()
            )
            out.write(file.readBytes())
            out.write("\r\n".toByteArray())
        }

        onProgress("上传 lib.so（${libSo.length()} 字节）…")
        filePart("libso", libSo, "application/octet-stream")
        if (nativeSo != null && nativeSo.exists()) {
            onProgress("上传 libygsiyu.so（${nativeSo.length()} 字节）…")
            filePart("native_so", nativeSo, "application/octet-stream")
        }

        field("package_name", packageName)
        field("version_name", versionName)
        field("version_code", versionCode)
        field("app_name", appName)
        field("dek", dek)
        field("sok", sok)
        field("sign_key", signKey)
        field("sign_b64", signB64)
        field("pwd_key", pwdKey)
        field("mode", mode)
        field("format", "json")

        out.write("--$boundary--\r\n".toByteArray())

        onProgress("等待服务端解密…")
        val resp = postMultipart("/decrypt", out.toByteArray(), boundary)
        parseDecryptResponse(resp)
    }

    /** 按 lib.so 的 sha256 查缓存，命中可省一次解密 */
    fun cacheLookup(libSha256: String): Result<DecryptResult?> = runCatching {
        val conn = (URL("$BASE_URL/cache_lookup").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        conn.outputStream.use {
            it.write(JSONObject().put("lib_sha256", libSha256).toString().toByteArray())
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val json = JSONObject(body)
        if (!json.optBoolean("cache_hit")) null else parseDecryptResponse(body)
    }

    // ================= 内部工具 =================

    private fun postMultipart(path: String, body: ByteArray, boundary: String): String {
        val conn = (URL("$BASE_URL$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 30_000
            readTimeout = TIMEOUT_MS
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setFixedLengthStreamingMode(body.size)
        }
        try {
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            Log.d(TAG, "$path -> HTTP $code, ${text.length} 字符")
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).optString("error") }.getOrNull()
                error(msg?.takeIf { it.isNotBlank() } ?: "服务端返回 HTTP $code")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun parseDecryptResponse(body: String): DecryptResult {
        val json = JSONObject(body)
        if (!json.optBoolean("ok")) {
            return DecryptResult(false, json.optString("error", "解密失败"))
        }
        val files = ArrayList<FileEntry>()
        json.optJSONObject("files")?.let { obj ->
            obj.keys().forEach { k -> files.add(FileEntry(k, obj.optString(k))) }
        }
        val failed = ArrayList<FailedEntry>()
        json.optJSONArray("failed")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                failed.add(FailedEntry(o.optString("name"), o.optString("error")))
            }
        }
        val strategy = LinkedHashMap<String, String>()
        json.optJSONObject("strategy")?.let { obj ->
            obj.keys().forEach { k -> strategy[k] = obj.optString(k) }
        }
        return DecryptResult(
            ok = true,
            message = json.optString("message", "解密成功"),
            entryFile = json.optStringOrNull("entry_file"),
            files = files,
            failed = failed,
            strategy = strategy,
            cacheHit = json.optBoolean("cache_hit", false)
        )
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val v = optString(key)
        return v.takeIf { it.isNotBlank() && it != "null" }
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")
}
