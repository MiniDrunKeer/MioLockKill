package mio.lock.kill.ui.common.viewmodel.protect

import android.content.Context
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import org.json.JSONArray

object AutoProtectRecordStore {

    private const val TAG = "AutoProtectRecordStore"
    private const val PREFS = "auto_protect_records"
    private const val KEY_RECORDS = "records"
    private const val MAX_RECORDS = 200

    fun load(context: Context): List<AutoProtectRecord> {
        return try {
            val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_RECORDS, null) ?: return emptyList()
            val arr = JSONArray(json)
            val list = mutableListOf<AutoProtectRecord>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(AutoProtectRecord.fromJson(o))
            }
            list
        } catch (e: Exception) {
            AppLogger.e(TAG, "加载失败: ${e.message}")
            emptyList()
        }
    }

    fun add(context: Context, record: AutoProtectRecord) {
        try {
            val list = load(context).toMutableList()
            list.add(0, record)
            while (list.size > MAX_RECORDS) list.removeAt(list.size - 1)
            save(context, list)
        } catch (e: Exception) {
            AppLogger.e(TAG, "保存失败: ${e.message}")
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_RECORDS).apply()
    }

    private fun save(context: Context, list: List<AutoProtectRecord>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_RECORDS, arr.toString()).apply()
    }
}
