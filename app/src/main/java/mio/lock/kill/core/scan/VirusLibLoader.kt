package mio.lock.kill.core.scan

import mio.lock.kill.core.net.HttpUtil

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 病毒库加载器。
 *
 * 职责：
 *  1. 从本地缓存读取 VirusLib（扫描时用）
 *  2. 从服务器增量更新（比 update_time，相同则跳过）
 *  3. 更新成功后写回本地缓存
 *
 * 缓存用 SharedPreferences，Key：
 *   virus_lib_json        解密后的完整 JSON 字符串
 *   virus_lib_modify      服务器返回的密文串（保留，便于排查）
 *   virus_lib_update_time 服务器 JSON 里的 update_time（版本号，毫秒）
 *   virus_lib_updated_at  上次成功更新的本地时间戳（毫秒）
 */
object VirusLibLoader {

    private const val SP_NAME = "mio_virus_lib"
    private const val KEY_JSON = "virus_lib_json"
    private const val KEY_MODIFY = "virus_lib_modify"
    private const val KEY_UPDATE_TIME = "virus_lib_update_time"   // 新增：服务器版本时间
    private const val KEY_UPDATED_AT = "virus_lib_updated_at"

    // ====== 轻鸽文档系统（远程文档）======
    private const val API_ECHO = ""   // 开源版本不包含后台：原地址已移除
    // 开源版本不包含后台，凭据已清空
    private const val ADMIN = ""
    private const val DOC_FILE = "病毒库.txt"                       // 文档名

    // ====== 原服务器配置（已跑路，保留备查）======
    // 开源版本不包含后台
    // private const val APPID = "2433"
    // private const val KEY = "1791070220"
    // private const val DOC_ID = "1"

    // ====== 更新结果 ======
    sealed interface UpdateResult {
        /** 服务器 update_time 与本地相同，无需更新 */
        data object AlreadyLatest : UpdateResult

        /** 更新成功，lib 是新解析的病毒库 */
        data class Updated(val lib: VirusLib) : UpdateResult

        /** 更新失败，msg 是原因 */
        data class Failed(val msg: String) : UpdateResult
    }

    // ====== 读缓存 ======

    fun getCached(context: Context): VirusLib {
        val sp = context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
        val json = sp.getString(KEY_JSON, null) ?: return VirusLib.EMPTY
        return VirusLib.fromJsonString(json)
    }

    fun getCachedModify(context: Context): String {
        val sp = context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
        return sp.getString(KEY_MODIFY, "") ?: ""
    }

    /** 新增：本地缓存的服务器版本时间（update_time） */
    fun getCachedUpdateTime(context: Context): Long {
        val sp = context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
        return sp.getLong(KEY_UPDATE_TIME, 0L)
    }

    fun getCachedUpdatedAt(context: Context): Long {
        val sp = context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
        return sp.getLong(KEY_UPDATED_AT, 0L)
    }

    fun hasCache(context: Context): Boolean {
        val sp = context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
        return !sp.getString(KEY_JSON, null).isNullOrBlank()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    // ====== 更新 ======

    /**
     * 增量更新病毒库。
     * - 请求轻鸽 fileecho.php，拿到文档内容（加密后的密文串）
     * - AES 解密得到 JSON，读出 update_time 作为版本号
     * - update_time 与本地缓存相同 → AlreadyLatest
     * - 不同 → 解析 VirusLib，写入缓存
     * - 请求失败 / 文档不存在 → Failed
     */
    suspend fun update(context: Context): UpdateResult = withContext(Dispatchers.IO) {
        try {
            // 开源版本不包含后台：地址为空直接返回提示
            if (API_ECHO.isBlank()) return@withContext UpdateResult.Failed("开源版本不包含后台服务")
            val params = mapOf(
                "user" to ADMIN,      // 后台账号
                "file" to DOC_FILE    // 文档名
            )
            val resp = HttpUtil.get(API_ECHO, params)
            val remoteEncrypted = resp?.trim() ?: ""

            // 文档为空或后端返回错误提示文字
            if (remoteEncrypted.isEmpty()) {
                return@withContext UpdateResult.Failed("文档为空或不存在")
            }
            if (remoteEncrypted.contains("不存在")
                || remoteEncrypted.contains("错误")
                || remoteEncrypted.contains("失败")
            ) {
                return@withContext UpdateResult.Failed(remoteEncrypted)
            }

            // AES 解密
            val plain = AESUtil.decrypt(remoteEncrypted)

            // 读服务器版本时间（update_time）
            val remoteUpdateTime = try {
                JSONObject(plain).optLong("update_time", 0L)
            } catch (e: Exception) {
                return@withContext UpdateResult.Failed("解密后 JSON 解析失败: ${e.message}")
            }

            // 没有 update_time 视为旧数据，无法比版本，直接按内容更新一次
            val localUpdateTime = getCachedUpdateTime(context)

            // 服务器版本时间与本地相同 → 已是最新
            if (remoteUpdateTime > 0 && remoteUpdateTime == localUpdateTime) {
                return@withContext UpdateResult.AlreadyLatest
            }

            // 需要更新：解析 VirusLib
            val lib = VirusLib.fromJsonString(plain)

            // 写回缓存
            val sp = context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
            sp.edit()
                .putString(KEY_JSON, VirusLib.toJsonString(lib))
                .putString(KEY_MODIFY, remoteEncrypted)
                .putLong(KEY_UPDATE_TIME, remoteUpdateTime)
                .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
                .apply()

            return@withContext UpdateResult.Updated(lib)
        } catch (e: Exception) {
            return@withContext UpdateResult.Failed(e.message ?: "未知错误")
        }
    }
}