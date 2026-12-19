package mio.lock.kill.core.net

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 病毒库 HTTP 请求工具。
 * 从后台 HttpUtil.java 移植而来，改成 Kotlin，加了异常兜底。
 */
object HttpUtil {

    /**
     * POST 表单请求。
     * @param apiUrl 请求地址
     * @param params 表单参数
     * @return 响应字符串
     * @throws Exception 网络错误 / HTTP 非 200
     */
    fun post(apiUrl: String, params: Map<String, String>): String {
        val body = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

        val url = URL(apiUrl)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 10000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }

        try {
            conn.outputStream.use { os ->
                os.write(body.toByteArray(Charsets.UTF_8))
                os.flush()
            }

            val code = conn.responseCode
            if (code != 200) {
                throw Exception("HTTP $code")
            }

            val reader = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8"))
            val sb = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                sb.append(line)
            }
            reader.close()
            return sb.toString()
        } finally {
            conn.disconnect()
        }
    }

    /**
     * POST JSON 请求，支持自定义 header 和超时。
     */
    fun postJson(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        timeoutSeconds: Int = 60,
    ): String {
        val url = URL(url)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = timeoutSeconds * 1000
            readTimeout = timeoutSeconds * 1000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { os ->
                os.write(body.toByteArray(Charsets.UTF_8))
                os.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val reader = BufferedReader(InputStreamReader(stream, "UTF-8"))
            val sb = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                sb.append(line)
            }
            reader.close()
            if (code !in 200..299) {
                throw Exception("HTTP $code: ${sb}")
            }
            return sb.toString()
        } finally {
            conn.disconnect()
        }
    }

    // ==================== GET 请求（重写）====================

    /**
     * GET 请求（带 query 参数）。
     * @param url      请求地址（可带或不带 ?）
     * @param params   会拼到 URL query 上，例如 mapOf("admin" to "xxx", "file" to "notice")
     * @param headers  自定义 header，可选
     * @param timeoutSeconds 超时秒数
     */
    fun get(
        url: String,
        params: Map<String, String> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
        timeoutSeconds: Int = 60,
    ): String {
        val query = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val fullUrl = if (query.isEmpty()) {
            url
        } else {
            url + (if (url.contains("?")) "&" else "?") + query
        }

        val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutSeconds * 1000
            readTimeout = timeoutSeconds * 1000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Accept-Encoding", "identity")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val reader = BufferedReader(InputStreamReader(stream, "UTF-8"))
            val sb = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                sb.append(line)
            }
            reader.close()
            if (code !in 200..299) {
                throw Exception("HTTP $code: ${sb.take(500)}")
            }
            return sb.toString()
        } finally {
            conn.disconnect()
        }
    }

    // 兼容旧调用：只传 url 的 get(url, headers) 版本
    // 注意：旧代码若是 get(url, mapOf("Key" to "Value")) 想传 header，
    // 现在会被当成 query 参数；如有此类调用请改成 get(url, headers = mapOf(...))
    fun getWithHeaders(
        url: String,
        headers: Map<String, String> = emptyMap(),
        timeoutSeconds: Int = 60,
    ): String = get(url, emptyMap(), headers, timeoutSeconds)

    // ==================== 异步请求（给 AI 用）====================

    private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 MioLockKill/1.0"

    /**
     * 异步 HTTP 请求，内部切 IO 线程，加 UA，超时 + 重试 3 次。
     * @param method "GET" / "POST"
     * @param body POST 时的 body，GET 传 null
     */
    suspend fun httpRequest(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        timeoutSeconds: Int = 120,
        retries: Int = 3,
    ): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        var lastErr: Exception? = null
        for (attempt in 1..retries) {
            try {
                return@withContext doRequest(url, method, headers, body, timeoutSeconds)
            } catch (e: Exception) {
                lastErr = e
                if (attempt < retries) {
                    kotlinx.coroutines.delay(1000L * attempt)
                }
            }
        }
        throw lastErr ?: Exception("请求失败")
    }

    private fun doRequest(
        url: String,
        method: String,
        headers: Map<String, String>,
        body: String?,
        timeoutSeconds: Int,
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = timeoutSeconds * 1000
            readTimeout = timeoutSeconds * 1000
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Accept-Encoding", "identity") // 禁用压缩，避免解析问题
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            if (body != null) {
                conn.outputStream.use { os ->
                    os.write(body.toByteArray(Charsets.UTF_8))
                    os.flush()
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (stream != null) {
                val reader = BufferedReader(InputStreamReader(stream, "UTF-8"))
                val sb = StringBuilder()
                var line: String?
                while (reader.readLine().also { line = it } != null) sb.append(line)
                reader.close()
                sb.toString()
            } else ""
            if (code !in 200..299) throw Exception("HTTP $code: ${text.take(500)}")
            return text
        } finally {
            conn.disconnect()
        }
    }
}