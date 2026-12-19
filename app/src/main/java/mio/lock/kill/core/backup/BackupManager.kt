package mio.lock.kill.core.backup

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import mio.lock.kill.BuildConfig
import mio.lock.kill.core.aianalyze.WorkDir
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupManager {

    private const val PREFS_DIR = "shared_prefs"
    private const val BACKUP_DIR = "/storage/emulated/0/MioLockKill/backup"

    private val EXCLUDED_PREFS = setOf("ai_providers")
    private val EXCLUDED_KEYS = setOf("apiKey", "api_key", "key", "token", "password", "secret")

    data class BackupResult(val file: File, val prefsCount: Int, val size: Long, val includeWorkDir: Boolean)
    data class ImportResult(val prefsRestored: Int, val workDirRestored: Boolean, val message: String)

    fun export(context: Context, includeWorkDir: Boolean): BackupResult {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val outDir = File(BACKUP_DIR).apply { mkdirs() }
        val outFile = File(outDir, "mio_backup_$timestamp.miobak")

        val prefsDir = File(context.applicationInfo.dataDir, PREFS_DIR)
        val prefNames = prefsDir.listFiles { f -> f.isFile && f.name.endsWith(".xml") }
            ?.map { it.nameWithoutExtension }
            ?.filter { it !in EXCLUDED_PREFS }
            ?.sorted() ?: emptyList()

        ZipOutputStream(outFile.outputStream().buffered()).use { zip ->
            val manifest = BackupManifest(
                appVersion = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
                packageName = context.packageName,
                androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                createdAt = System.currentTimeMillis(),
                prefsCount = prefNames.size,
                includeWorkDir = includeWorkDir,
            )
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toJson().toByteArray())
            zip.closeEntry()

            for (name in prefNames) {
                val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                zip.putNextEntry(ZipEntry("prefs/$name.json"))
                zip.write(prefsToJson(prefs).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            zip.putNextEntry(ZipEntry("diagnosis.txt"))
            zip.write(DiagnosisReport.build(context).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            if (includeWorkDir) {
                val root = WorkDir.root
                if (root.exists()) {
                    root.walkTopDown().forEach { f ->
                        if (f.isFile && !f.absolutePath.contains("/backup/")) {
                            val rel = f.absolutePath.removePrefix(root.absolutePath).trimStart('/')
                            zip.putNextEntry(ZipEntry("workdir/$rel"))
                            zip.write(f.readBytes())
                            zip.closeEntry()
                        }
                    }
                }
            }
        }
        return BackupResult(outFile, prefNames.size, outFile.length(), includeWorkDir)
    }

    fun import(context: Context, backupFile: File, merge: Boolean): ImportResult {
        var prefsRestored = 0
        var workDirRestored = false
        val prefsDir = File(context.applicationInfo.dataDir, PREFS_DIR).apply { mkdirs() }
        if (!merge) {
            prefsDir.listFiles { f -> f.name.endsWith(".xml") }
                ?.filter { it.nameWithoutExtension !in EXCLUDED_PREFS }
                ?.forEach { it.delete() }
        }
        ZipInputStream(backupFile.inputStream().buffered()).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                val bytes = zip.readBytes()
                when {
                    name.startsWith("prefs/") && name.endsWith(".json") -> {
                        val prefName = name.removePrefix("prefs/").removeSuffix(".json")
                        if (prefName !in EXCLUDED_PREFS) {
                            restorePref(context, prefName, bytes)
                            prefsRestored++
                        }
                    }
                    name.startsWith("workdir/") -> {
                        val rel = name.removePrefix("workdir/")
                        val target = File(WorkDir.root, rel)
                        target.parentFile?.mkdirs()
                        target.writeBytes(bytes)
                        workDirRestored = true
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return ImportResult(prefsRestored, workDirRestored,
            "导入完成：$prefsRestored 个配置${if (workDirRestored) "，工作目录已恢复" else ""}")
    }

    private fun prefsToJson(prefs: SharedPreferences): String {
        val o = JSONObject()
        for ((k, v) in prefs.all) {
            if (k in EXCLUDED_KEYS) continue
            when (v) {
                null -> {}
                is Set<*> -> o.put(k, JSONArray(v.toList()))
                is String -> o.put(k, v)
                is Int -> o.put(k, v)
                is Long -> o.put(k, v)
                is Float -> o.put(k, v.toDouble())
                is Boolean -> o.put(k, v)
                else -> o.put(k, v.toString())
            }
        }
        return o.toString(2)
    }

    private fun restorePref(context: Context, prefName: String, bytes: ByteArray) {
        val json = try { JSONObject(String(bytes, Charsets.UTF_8)) } catch (e: Exception) { return }
        val editor = context.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit()
        json.keys().forEach { key ->
            if (key in EXCLUDED_KEYS) return@forEach
            when (val v = json.get(key)) {
                is Boolean -> editor.putBoolean(key, v)
                is Int -> editor.putInt(key, v)
                is Long -> editor.putLong(key, v)
                is Double -> editor.putFloat(key, v.toFloat())
                is String -> editor.putString(key, v)
                is JSONArray -> {
                    val set = mutableSetOf<String>()
                    for (i in 0 until v.length()) set.add(v.getString(i))
                    editor.putStringSet(key, set)
                }
                else -> editor.putString(key, v.toString())
            }
        }
        editor.apply()
    }
}
