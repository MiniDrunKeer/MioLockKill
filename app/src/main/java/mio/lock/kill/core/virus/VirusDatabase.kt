package mio.lock.kill.core.virus

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 病毒库条目。
 *
 * 三种匹配维度，命中任一即判定为风险：
 *  1. [packageName]  直接匹配包名（最准）
 *  2. [nameKeyword]  匹配应用显示名中的关键词（识别改包名但名字没改的）
 *  3. [certHash]     匹配签名证书 SHA-256（识别同作者批量出的马）
 */
data class VirusEntry(
    /** 唯一标识，用于去重与后台管理 */
    val id: String,
    /** 规则显示名 */
    val name: String,
    /** 风险等级：1 极低 / 2 低 / 3 中 / 4 高 / 5 极高 */
    val level: Int,
    /** 精确包名，空表示不按包名匹配 */
    val packageName: String = "",
    /** 应用名关键词，逗号分隔，空表示不匹配 */
    val nameKeyword: String = "",
    /** 签名证书 SHA-256（大写），空表示不匹配 */
    val certHash: String = "",
    /** 命中后的处置方式 */
    val action: String = ACTION_ASK,
    /** 规则说明 */
    val description: String = "",
    /** 提交者 QQ，用于展示特征来源 */
    val authorQq: String = "",
    /** 是否启用 */
    val enabled: Boolean = true
) {
    /**
     * 检查单个应用是否命中本规则。
     */
    fun match(info: AppFingerprint): MatchResult? {
        if (!enabled) return null

        // 1. 包名精确匹配
        if (packageName.isNotBlank() && info.packageName == packageName) {
            return MatchResult(this, MatchType.PACKAGE)
        }

        // 2. 签名匹配（忽略大小写，兼容小写粘贴）
        if (certHash.isNotBlank() && info.certSha256.isNotBlank()) {
            if (info.certSha256.equals(certHash, ignoreCase = true)) {
                return MatchResult(this, MatchType.CERT)
            }
        }

        // 3. 应用名关键词
        if (nameKeyword.isNotBlank() && info.label.isNotBlank()) {
            val keywords = nameKeyword.split(",", "，")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (keywords.any { info.label.contains(it, ignoreCase = true) }) {
                return MatchResult(this, MatchType.NAME)
            }
        }

        return null
    }

    companion object {
        const val ACTION_ASK = "ask"
        const val ACTION_FREEZE = "freeze"
        const val ACTION_UNINSTALL = "uninstall"
        const val ACTION_WARN = "warn"
    }
}

enum class MatchType(val label: String) {
    PACKAGE("包名"),
    NAME("应用名"),
    CERT("签名")
}

data class MatchResult(val entry: VirusEntry, val type: MatchType)

/**
 * 应用指纹：扫描时提取的判定依据。
 */
data class AppFingerprint(
    val packageName: String,
    val label: String,
    val certSha256: String,
    val versionName: String,
    val isSystem: Boolean,
    val installer: String?,
    /** 请求的敏感权限数量 */
    val dangerousPermissionCount: Int
)

/**
 * 病毒库。
 *
 * 支持从内置 JSON 与本地文件加载，本地文件优先（便于热更新）。
 */
object VirusDatabase {

    private const val TAG = "VirusDatabase"
    private const val PREFS = "virus_db"
    private const val KEY_RULES = "rules_json"
    private const val KEY_VERSION = "rules_version"

    @Volatile
    private var entries: List<VirusEntry> = emptyList()

    val all: List<VirusEntry> get() = entries

    /** 直接安装一份规则（来自 VirusRepository） */
    fun install(list: List<VirusEntry>) {
        entries = list
        Log.i(TAG, "病毒库已安装：" + list.size + " 条")
    }

    val enabledCount: Int get() = entries.count { it.enabled }

    /**
     * 加载内置规则 + 本地覆盖。
     */
    fun load(context: Context) {
        val list = mutableListOf<VirusEntry>()

        // 1. 内置规则
        runCatching {
            list += parse(BuiltinRules.JSON)
        }.onFailure { Log.e(TAG, "内置规则解析失败", it) }

        // 2. 本地规则（热更新覆盖）
        runCatching {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val local = prefs.getString(KEY_RULES, null)
            if (!local.isNullOrBlank()) {
                val localList = parse(local)
                // 同 id 覆盖
                val map = LinkedHashMap<String, VirusEntry>()
                list.forEach { map[it.id] = it }
                localList.forEach { map[it.id] = it }
                list.clear()
                list += map.values
            }
        }.onFailure { Log.e(TAG, "本地规则解析失败", it) }

        entries = list
        Log.i(TAG, "病毒库已加载：${list.size} 条，启用 ${list.count { it.enabled }} 条")
    }

    /**
     * 保存规则到本地。
     */
    fun save(context: Context, json: String): Boolean {
        return runCatching {
            val parsed = parse(json)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_RULES, json)
                .apply()
            entries = parsed
            true
        }.getOrElse {
            Log.e(TAG, "保存规则失败", it)
            false
        }
    }

    /**
     * 解析规则 JSON。格式支持数组或 {rules:[...]}。
     */
    fun parse(json: String): List<VirusEntry> {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return emptyList()

        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            JSONObject(trimmed).optJSONArray("rules") ?: return emptyList()
        }

        val out = ArrayList<VirusEntry>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            runCatching {
                out += VirusEntry(
                    id = o.optString("id").ifBlank { o.optString("packageName", "rule_$i") },
                    name = o.optString("name", "规则 ${i + 1}"),
                    level = o.optInt("level", 2).coerceIn(1, 5),
                    packageName = o.optString("packageName", ""),
                    nameKeyword = o.optString("nameKeyword", ""),
                    certHash = o.optString("certHash", ""),
                    action = o.optString("action", VirusEntry.ACTION_ASK),
                    description = o.optString("description", ""),
                    authorQq = o.optString("authorQq", ""),
                    enabled = o.optBoolean("enabled", true)
                )
            }
        }
        return out
    }

    /**
     * 检查一个应用，返回所有命中的规则。
     */
    fun check(info: AppFingerprint): List<MatchResult> {
        val results = ArrayList<MatchResult>()
        for (entry in entries) {
            entry.match(info)?.let { results += it }
        }
        return results
    }

    /**
     * 提取应用指纹。
     */
    fun fingerprint(context: Context, packageName: String): AppFingerprint? {
        val pm = context.packageManager
        return runCatching {
            val pi = if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(
                        (PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_PERMISSIONS).toLong()
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_PERMISSIONS
                )
            }
            buildFingerprint(pm, pi)
        }.getOrNull()
    }

    fun fingerprint(context: Context, pi: PackageInfo): AppFingerprint? =
        runCatching { buildFingerprint(context.packageManager, pi) }.getOrNull()

    private fun buildFingerprint(pm: PackageManager, pi: PackageInfo): AppFingerprint {
        val appInfo = pi.applicationInfo
        val label = appInfo?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() } ?: ""

        val certSha256 = extractCertSha256(pi)

        val isSystem = appInfo != null &&
                ((appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0)

        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= 30) {
                pm.getInstallSourceInfo(pi.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(pi.packageName)
            }
        }.getOrNull()

        val dangerousCount = pi.requestedPermissions?.count { permission ->
            permission.startsWith("android.permission.") &&
                    (permission.contains("SYSTEM_ALERT_WINDOW") ||
                            permission.contains("BIND_ACCESSIBILITY_SERVICE") ||
                            permission.contains("REQUEST_INSTALL_PACKAGES") ||
                            permission.contains("DEVICE_ADMIN") ||
                            permission.contains("WRITE_SECURE_SETTINGS"))
        } ?: 0

        return AppFingerprint(
            packageName = pi.packageName,
            label = label,
            certSha256 = certSha256,
            versionName = pi.versionName ?: "",
            isSystem = isSystem,
            installer = installer,
            dangerousPermissionCount = dangerousCount
        )
    }

    /**
     * 取第一个签名证书的 SHA-256（hex，小写）。
     */
    private fun extractCertSha256(pi: PackageInfo): String {
        return runCatching {
            val signatures = if (Build.VERSION.SDK_INT >= 28) {
                pi.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                pi.signatures
            } ?: return ""

            if (signatures.isEmpty()) return ""

            val md = java.security.MessageDigest.getInstance("SHA-256")
            val digest = md.digest(signatures[0].toByteArray())
            digest.joinToString("") { "%02X".format(it) }
        }.getOrDefault("")
    }
}
