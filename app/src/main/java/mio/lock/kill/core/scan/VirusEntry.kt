package mio.lock.kill.core.scan

import org.json.JSONArray
import org.json.JSONObject

/**
 * 病毒库数据结构。
 *
 * 对应后台管理端的 Virus.java，字段保持一致：
 *   name    病毒名称
 *   package 包名（命中即判定为确定病毒）
 *   sign    签名（命中只加分）
 *   desc    病毒介绍
 */
data class VirusEntry(
    val name: String = "",
    val packageName: String = "",
    val sign: String = "",
    val desc: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("package", packageName)
        put("sign", sign)
        put("desc", desc)
    }

    companion object {
        fun fromJson(o: JSONObject): VirusEntry = VirusEntry(
            name = o.optString("name", ""),
            packageName = o.optString("package", ""),
            sign = o.optString("sign", ""),
            desc = o.optString("desc", "")
        )
    }
}

/**
 * 病毒库整体数据（解密后的 JSON 根对象）。
 *
 * 结构：
 * {
 *   "virus":    [ { name, package, sign, desc }, ... ],
 *   "keywords": [ "关键词1", "关键词2", ... ],
 *   "packages": [ "包名1", "包名2", ... ]
 * }
 */
data class VirusLib(
    val virusList: List<VirusEntry> = emptyList(),
    val keywordList: List<String> = emptyList(),
    val packageList: List<String> = emptyList()
) {
    val totalCount: Int
        get() = virusList.size + keywordList.size + packageList.size

    companion object {

        val EMPTY = VirusLib()

        /**
         * 从解密后的 JSON 字符串解析。
         * 解析失败返回 EMPTY。
         */
        fun fromJsonString(plain: String?): VirusLib {
            if (plain.isNullOrBlank()) return EMPTY
            return try {
                val root = JSONObject(plain.trim())
                val virusList = mutableListOf<VirusEntry>()
                val keywordList = mutableListOf<String>()
                val packageList = mutableListOf<String>()

                root.optJSONArray("virus")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val v = VirusEntry.fromJson(obj)
                        if (v.name.isNotEmpty() || v.packageName.isNotEmpty() || v.sign.isNotEmpty()) {
                            virusList.add(v)
                        }
                    }
                }

                root.optJSONArray("keywords")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i, "").trim()
                        if (s.isNotEmpty()) keywordList.add(s)
                    }
                }

                root.optJSONArray("packages")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i, "").trim()
                        if (s.isNotEmpty()) packageList.add(s)
                    }
                }

                VirusLib(virusList, keywordList, packageList)
            } catch (e: Exception) {
                EMPTY
            }
        }

        fun toJsonString(lib: VirusLib): String {
            val root = JSONObject()
            root.put("virus", JSONArray().apply {
                lib.virusList.forEach { put(it.toJson()) }
            })
            root.put("keywords", JSONArray().apply {
                lib.keywordList.forEach { put(it) }
            })
            root.put("packages", JSONArray().apply {
                lib.packageList.forEach { put(it) }
            })
            return root.toString()
        }
    }
}