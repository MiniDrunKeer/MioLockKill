package mio.lock.kill.ui.common.viewmodel.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mio.lock.kill.core.net.YunjuApi
import mio.lock.kill.ui.common.data.UpdateInfo
import mio.lock.kill.ui.common.data.UpdateResult

/**
 * 更新仓库。
 *
 * 数据源：云居后台 update/gx_update.php
 * 参数：appid + key
 * 返回：{ code, msg, version, update_log, download_url, update_switch }
 */
object UpdateRepository {

    suspend fun checkUpdate(): UpdateResult = withContext(Dispatchers.IO) {
        try {
            val data = YunjuApi.checkVersion()
                ?: return@withContext UpdateResult.Failure("版本检查失败")

            if (data.version.isBlank()) {
                return@withContext UpdateResult.Failure("返回版本号为空")
            }

            UpdateResult.Success(
                UpdateInfo(
                    version = data.version,
                    updateLog = normalize(data.updateLog),
                    downloadUrl = data.downloadUrl,
                    // 后台开关关掉时不弹更新
                    updateSwitch = data.switch && data.downloadUrl.isNotBlank()
                )
            )
        } catch (e: Exception) {
            UpdateResult.Failure(e.message ?: "网络异常")
        }
    }

    private fun normalize(text: String): String = text
        .replace("<br/>", "\n")
        .replace("<br />", "\n")
        .replace("<br>", "\n")
        .replace("&nbsp;", " ")
        .trim()
}
