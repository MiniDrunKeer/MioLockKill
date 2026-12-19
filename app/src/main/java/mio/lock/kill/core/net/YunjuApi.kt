package mio.lock.kill.core.net

import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 云居后台 API 客户端。
 *
 * 域名规则（实测，勿改）：
 *  （开源版本不包含后台服务）
 *  （yunju 不带端口会 403，实测不可用）
 */
object YunjuApi {

    private const val TAG = "YunjuApi"

    /** APPID / KEY（由用户提供） */
    // 开源版本不包含后台，凭据已清空
    const val APPID = ""
    const val KEY = ""

    /** 公告接口使用的后台账号（与 appid 不同，实测 2433 会返回"账号不存在"） */
    const val USER = ""

    // 开源版本不包含后台服务
    private const val BASE_NOTICE = ""
    private const val BASE_YUNJU = ""

    // ---------- 端点 ----------
    private const val EP_NOTICE = "$BASE_NOTICE/notice_obtain.php"
    private const val EP_FEEDBACK = "${BASE_YUNJU}/API/fk_tj.php"
    private const val EP_VERSION = "$BASE_NOTICE/update_obtain.php"
    private const val EP_DONATE_ADD = "$BASE_YUNJU/donate/add.php"
    private const val EP_DONATE_LIST = "$BASE_YUNJU/donate/list.php"
    private const val EP_DONATE_DEL = "$BASE_YUNJU/donate/del.php"
    private const val EP_DONATE_EDIT = "$BASE_YUNJU/donate/edit.php"
    private const val EP_NOTICE_SEND = "$BASE_YUNJU/notice/send_notice.php"
    private const val EP_NOTICE_LIST = "$BASE_YUNJU/notice/list.php"
    private const val EP_NOTICE_DEL = "$BASE_YUNJU/notice/del_notice.php"

    // ---------- 超时 ----------
    private const val CONNECT_TIMEOUT = 10_000
    private const val READ_TIMEOUT = 15_000

    // ============================================================
    // 结果类型
    // ============================================================

    data class ApiResult(
        val ok: Boolean,
        val code: Int,
        val msg: String,
        val json: JSONObject?
    )

    data class NoticeData(val content: String, val version: String, val downloadUrl: String)

    data class UpdateData(
        val version: String,
        val updateLog: String,
        val downloadUrl: String,
        val switch: Boolean
    )

    data class DonateRecord(
        val id: String,
        val money: String,
        val username: String,
        val qq: String,
        val addtime: String,
        val rank: String
    )

    data class NoticeItem(
        val id: String,
        val title: String,
        val content: String,
        val time: String,
        val stamp: Long,
        val read: Boolean,
        val top: Boolean
    )

    // ============================================================
    // 请求
    // ============================================================

    /**
     * 通用请求。参数非空时走 POST，否则走 GET。
     */
    private fun request(url: String, params: Map<String, String>): ApiResult {
        // 开源版本不包含后台：地址为空时直接返回，不发起任何网络请求
        if (url.isBlank()) return ApiResult(false, -1, "开源版本不包含后台服务", null)
        return try {
            val encoded = params.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }

            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }

            conn.outputStream.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            conn.disconnect()

            Log.d(TAG, "${url.substringAfterLast("/")} -> HTTP $code, ${body.length} chars")

            val json = runCatching { JSONObject(body) }.getOrNull()
            if (json == null) {
                return ApiResult(false, -1, "响应解析失败（HTTP $code）：${body.take(120)}", null)
            }

            val rcode = json.optInt("code", -1)
            // 部分接口把 code 返回成字符串（"-1" / "1"），统一转成 Int 判断
            val ok = if (rcode == -1) {
                json.optString("code", "").trim() == "1"
            } else {
                rcode == 1
            }
            ApiResult(ok, rcode, json.optString("msg", ""), json)
        } catch (e: Throwable) {
            Log.e(TAG, "请求失败: $url", e)
            ApiResult(false, -1, "${e.javaClass.simpleName}: ${e.message}", null)
        }
    }

    /** 原始文本请求（不走 JSON 解析），用于文档类接口 */
    private fun requestRaw(url: String, params: Map<String, String>): String? {
        return try {
        // 开源版本不包含后台
        if (url.isBlank()) return null
            val encoded = params.entries.joinToString("&") { (k, v) ->
                URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
            }
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            }
            conn.outputStream.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            conn.disconnect()
            Log.d(TAG, "raw " + url.substringAfterLast("/") + " -> HTTP " + code + ", " + body.length + " chars")
            if (code in 200..299) body else null
        } catch (e: Throwable) {
            Log.e(TAG, "raw 请求失败: " + url, e)
            null
        }
    }

    // ============================================================
    // 公告
    // ============================================================

    fun fetchNotice(): NoticeData? {
        val r = request(EP_NOTICE, mapOf("user" to USER, "appid" to APPID))
        if (!r.ok) return null
        val json = r.json ?: return null
        return NoticeData(
            content = json.optString("content", ""),
            version = json.optString("version", ""),
            downloadUrl = json.optString("url", "")
        )
    }

    fun fetchUpdate(): UpdateData? {
        return checkVersion()
    }

    // ============================================================
    // 版本检查
    // ============================================================

    /**
     * 检查更新。
     *
     * 接口：（开源版本不包含后台）
     * 参数：user（后台账号）、appid
     * 返回：code、msg、edition（版本号）、link（下载链接）、content（更新公告）
     */
    fun checkVersion(): UpdateData? {
        val r = request(EP_VERSION, mapOf("user" to USER, "appid" to APPID))
        if (!r.ok) return null
        val json = r.json ?: return null
        val edition = json.optString("edition", "")
        if (edition.isBlank()) return null
        return UpdateData(
            version = edition,
            updateLog = json.optString("content", ""),
            downloadUrl = json.optString("link", ""),
            switch = true
        )
    }
    // ============================================================
    // 反馈
    // ============================================================

    fun sendFeedback(content: String): ApiResult {
        if (content.isBlank()) return ApiResult(false, -1, "反馈内容不能为空", null)
        return request(
            EP_FEEDBACK,
            mapOf("appid" to APPID, "key" to KEY, "user" to USER, "content" to content)
        )
    }

    // ============================================================
    // 捐赠
    // ============================================================

    fun donateList(): List<DonateRecord> {
        val r = request(EP_DONATE_LIST, mapOf("appid" to APPID, "key" to KEY))
        if (!r.ok) return emptyList()
        val arr = r.json?.optJSONArray("list") ?: return emptyList()
        val out = ArrayList<DonateRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out += DonateRecord(
                id = o.optString("id"),
                money = o.optString("money"),
                username = o.optString("username"),
                qq = o.optString("qq"),
                addtime = o.optString("addtime"),
                rank = o.optString("rank")
            )
        }
        return out
    }

    fun donateAdd(money: String, username: String, qq: String): ApiResult =
        request(
            EP_DONATE_ADD,
            mapOf(
                "appid" to APPID, "key" to KEY,
                "money" to money, "username" to username, "qq" to qq
            )
        )

    fun donateDelete(id: String): ApiResult =
        request(EP_DONATE_DEL, mapOf("appid" to APPID, "key" to KEY, "id" to id))

    fun donateEdit(id: String, money: String?, username: String?, qq: String?): ApiResult {
        val params = mutableMapOf("appid" to APPID, "key" to KEY, "id" to id)
        money?.takeIf { it.isNotBlank() }?.let { params["money"] = it }
        username?.takeIf { it.isNotBlank() }?.let { params["username"] = it }
        qq?.takeIf { it.isNotBlank() }?.let { params["qq"] = it }
        return request(EP_DONATE_EDIT, params)
    }

    // ============================================================
    // 通知
    // ============================================================

    fun noticeList(): List<NoticeItem> {
        val r = request(EP_NOTICE_LIST, mapOf("appid" to APPID, "key" to KEY))
        if (!r.ok) return emptyList()
        val arr = r.json?.optJSONArray("list") ?: return emptyList()
        val out = ArrayList<NoticeItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out += NoticeItem(
                id = o.optString("id"),
                title = o.optString("title"),
                content = o.optString("content"),
                time = o.optString("time"),
                stamp = o.optLong("stamp", 0L),
                read = o.optInt("read", 0) == 1,
                top = o.optInt("top", 0) == 1
            )
        }
        return out.sortedWith(compareByDescending<NoticeItem> { it.top }.thenByDescending { it.stamp })
    }

    fun noticeSend(title: String, content: String): ApiResult =
        request(EP_NOTICE_SEND, mapOf("appid" to APPID, "key" to KEY, "title" to title, "content" to content))

    fun noticeDelete(id: String): ApiResult =
        request(EP_NOTICE_DEL, mapOf("appid" to APPID, "key" to KEY, "id" to id))

    // ============================================================
    // 文档（用于病毒库等纯文本资源下发）
    // ============================================================

    private const val EP_DOC_ECHO = ""   // 开源版本不包含后台

    /**
     * 读取云居文档系统中的纯文本资源。
     *
     * @param file 文档名，例如 病毒库.txt
     * @return 文档正文；失败或文档不存在返回 null
     */
    fun fetchDocument(file: String): String? {
        return runCatching {
            val raw = requestRaw(
                EP_DOC_ECHO,
                mapOf("user" to USER, "file" to file)
            )?.trim().orEmpty()
            if (raw.isEmpty()) return null
            if (raw.contains("不存在") || raw.contains("错误") || raw.contains("失败")) {
                Log.w(TAG, "文档读取失败: " + raw.take(100))
                return null
            }
            raw
        }.getOrElse {
            Log.e(TAG, "fetchDocument 异常", it)
            null
        }
    }
}
