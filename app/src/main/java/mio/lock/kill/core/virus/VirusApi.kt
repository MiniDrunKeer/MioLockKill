package mio.lock.kill.core.virus

import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 病毒库云端文档接口。
 *
 * 规则全部存放在云居文档「病毒库」中，客户端只读不写。
 *  - 读：file_api_query.php
 *  - 写：file_api_modify.php（仅后台 App 使用）
 */
object VirusApi {

    private const val TAG = "VirusApi"

    // 开源版本不包含后台
    const val BASE = ""
    // 开源版本不包含后台，凭据已清空
    const val DOC_USER = ""
    const val DOC_APPID = ""
    const val DOC_TITLE = "病毒库"
    const val DOC_ID = "1"

    /** 后台写入用 */
    const val DOC_PASS = ""

    private const val EP_QUERY = "$BASE/file_api_query.php"
    private const val EP_MODIFY = "$BASE/file_api_modify.php"

    private const val CONNECT_TIMEOUT = 10_000
    private const val READ_TIMEOUT = 20_000

    data class DocResult(
        val ok: Boolean,
        val msg: String,
        val title: String = "",
        val content: String = "",
        val modifiedAt: String = ""
    )

    // ============================================================
    // 读取
    // ============================================================

    /** 拉取病毒库文档内容 */
    fun fetchRules(): DocResult {
        val r = request(EP_QUERY, mapOf(
            "user" to DOC_USER,
            "appid" to DOC_APPID,
            "title" to DOC_TITLE,
            "id" to DOC_ID
        ))
        val json = r ?: return DocResult(false, "网络请求失败")

        val code = json.optString("code", "-1").trim()
        if (code != "1") {
            return DocResult(false, json.optString("msg", "获取失败"))
        }
        return DocResult(
            ok = true,
            msg = json.optString("msg", ""),
            title = json.optString("title", ""),
            content = json.optString("content", ""),
            modifiedAt = json.optString("modify", "")
        )
    }

    // ============================================================
    // 写入（后台 App 专用）
    // ============================================================

    /** 上传规则内容 */
    fun saveRules(content: String): DocResult {
        val r = request(EP_MODIFY, mapOf(
            "user" to DOC_USER,
            "pass" to DOC_PASS,
            "appid" to DOC_APPID,
            "title" to DOC_TITLE,
            "content" to content,
            "id" to DOC_ID
        ))
        val json = r ?: return DocResult(false, "网络请求失败")
        val code = json.optString("code", "-1").trim()
        return DocResult(
            ok = code == "1",
            msg = json.optString("msg", if (code == "1") "成功" else "失败")
        )
    }

    // ============================================================
    // 底层
    // ============================================================

    private fun request(url: String, params: Map<String, String>): JSONObject? {
        // 开源版本不包含后台：地址为空时不发请求
        if (url.isBlank()) return null
        return runCatching {
            val query = params.entries.joinToString("&") { (k, v) ->
                URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
            }
            val conn = (URL(url + "?" + query).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            conn.disconnect()

            Log.d(TAG, url.substringAfterLast("/") + " -> HTTP " + code + ", " + body.length + " chars")
            if (!body.trim().startsWith("{")) return null
            JSONObject(body)
        }.getOrElse {
            Log.e(TAG, "请求失败: $url", it)
            null
        }
    }
}
