package mio.lock.kill.ui.common.viewmodel.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mio.lock.kill.core.net.YunjuApi
import mio.lock.kill.ui.common.data.Announcement
import mio.lock.kill.ui.common.data.NoticeResult

/**
 * 公告仓库。
 *
 * 数据源：云居后台 notice_obtain.php
 * 参数：user + appid
 * 返回：{ code, msg, content }
 */
object NoticeRepository {

    suspend fun fetchNotice(): NoticeResult = withContext(Dispatchers.IO) {
        try {
            val data = YunjuApi.fetchNotice()
                ?: return@withContext NoticeResult.Failure("公告获取失败")

            val content = data.content
            if (content.isBlank()) {
                return@withContext NoticeResult.Failure("公告为空")
            }

            NoticeResult.Success(Announcement(content = normalize(content)))
        } catch (e: Exception) {
            NoticeResult.Failure(e.message ?: "网络异常")
        }
    }

    /** 把后端可能返回的 HTML 换行转成纯文本换行 */
    private fun normalize(text: String): String = text
        .replace("<br/>", "\n")
        .replace("<br />", "\n")
        .replace("<br>", "\n")
        .replace("&nbsp;", " ")
        .trim()
}
