package mio.lock.kill.sponsor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object SponsorRepository {

    private const val TAG = "SponsorRepository"

    // 开源版本不包含后台
    private const val API_URL = ""
    // 开源版本不包含后台，凭据已清空
    private const val APP_ID = ""
    private const val APP_KEY = ""

    suspend fun fetchSponsorList(): List<Sponsor> = withContext(Dispatchers.IO) {
        try {
            val url = "$API_URL?appid=$APP_ID&key=$APP_KEY"
            // 开源版本不包含后台：没有地址直接返回空列表
            if (API_URL.isBlank()) return@withContext emptyList()
            AppLogger.i(TAG, "请求: $url")

            val conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10000
            conn.readTimeout = 10000

            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()

            AppLogger.i(TAG, "响应: $text")

            val json = JSONObject(text)
            if (json.optString("code") != "1") {
                AppLogger.e(TAG, "接口返回失败: ${json.optString("msg")}")
                return@withContext emptyList()
            }

            val array = json.optJSONArray("list") ?: return@withContext emptyList()
            val result = mutableListOf<Sponsor>()
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                result.add(
                    Sponsor(
                        id = o.optInt("id", 0),
                        rank = o.optInt("rank", 0),
                        username = o.optString("username", ""),
                        qq = o.optString("qq", ""),
                        money = o.optString("money", ""),
                        addtime = o.optString("addtime", "")
                    )
                )
            }
            result.sortedByAmountDesc()
        } catch (e: Exception) {
            AppLogger.e(TAG, "请求失败: ${e.message}")
            emptyList()
        }
    }
}
