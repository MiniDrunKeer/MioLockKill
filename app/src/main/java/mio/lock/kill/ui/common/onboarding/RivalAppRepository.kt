package mio.lock.kill.ui.common.onboarding

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mio.lock.kill.core.net.HttpUtil

object RivalAppRepository {

    // 开源版本不包含后台
    private const val API_ECHO = ""
    // 开源版本不包含后台，凭据已清空
    private const val ADMIN = ""
    private const val DOC_FILE = "世子之争向来如此.txt"

    suspend fun fetchPackageList(): List<String> = withContext(Dispatchers.IO) {
        try {
            val resp = HttpUtil.get(
                API_ECHO,
                mapOf("user" to ADMIN, "file" to DOC_FILE)
            )
            val text = resp?.trim() ?: ""
            if (text.isEmpty()) return@withContext emptyList()
            if (text.contains("不存在") || text.contains("错误") || text.contains("失败")) {
                return@withContext emptyList()
            }

            // 关键：把 <br> / <br/> / <br /> 统一换成 \n，再切行
            val normalized = text
                .replace("<br/>", "\n")
                .replace("<br />", "\n")
                .replace("<br>", "\n")

            normalized.split("\n")
                .map { it.replace("\uFEFF", "").trim() }   // 去掉 BOM 和空白
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .distinct()
        } catch (e: Exception) {
            emptyList()
        }
    }
}