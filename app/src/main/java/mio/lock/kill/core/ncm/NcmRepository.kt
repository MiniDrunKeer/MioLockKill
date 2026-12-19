package mio.lock.kill.core.ncm

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * NCM 音乐文件管理：扫描目录、读取详情与封面、批量解密、压缩分享。
 */
object NcmRepository {

    /** 默认音乐目录 */
    const val DEFAULT_DIR = "/storage/emulated/0/Download/netease/cloudmusic/Music"

    /** 默认解密输出目录 */
    const val DEFAULT_OUT = "/storage/emulated/0/MioLockKill/Ncmdump"

    /** 解密输出目录 */
    fun outputDir(): File = File(DEFAULT_OUT)

    data class SongItem(
        val file: File,
        val isNcm: Boolean,
        /** 显示标题 */
        val title: String,
        val artist: String = "",
        val album: String = "",
        /** 秒 */
        val durationSec: Int = 0,
        val bitrate: Int = 0,
        val format: String = "",
        val sizeBytes: Long = 0,
        val coverFile: File? = null
    ) {
        val displayName: String
            get() = if (isNcm) file.name else title
    }

    /**
     * 扫描目录：NCM 在前、MP3 在后，各自按名称排序。
     */
    fun scan(dir: File): List<SongItem> {
        if (!dir.isDirectory) return emptyList()
        val files = dir.listFiles { f -> f.isFile }?.toList().orEmpty()

        val ncmFiles = files.filter { it.extension.equals("ncm", true) }.sortedBy { it.name.lowercase() }
        val mp3Files = files.filter {
            it.extension.equals("mp3", true) || it.extension.equals("flac", true)
        }.sortedBy { it.name.lowercase() }

        val ncmItems = ncmFiles.map { buildNcmItem(it) }
        val mp3Items = mp3Files.map { buildAudioItem(it) }
        return ncmItems + mp3Items
    }

    /** NCM：解析加密头里的元信息与内嵌封面 */
    private fun buildNcmItem(file: File): SongItem {
        val info = runCatching { NcmDecryptor.parse(file) }.getOrNull()
        val meta = info?.metadata
        val coverFile = info?.cover?.let { data ->
            runCatching {
                val dir = coverCacheDir()
                dir.mkdirs()
                val f = File(dir, "${file.name.hashCode().toUInt()}.jpg")
                if (!f.exists()) f.writeBytes(data)
                f
            }.getOrNull()
        }
        return SongItem(
            file = file,
            isNcm = true,
            title = meta?.name?.takeIf { it.isNotBlank() } ?: file.nameWithoutExtension,
            artist = meta?.artist.orEmpty(),
            album = meta?.album.orEmpty(),
            durationSec = (meta?.duration ?: 0) / 1000,
            bitrate = meta?.bitrate ?: 0,
            format = info?.audioFormat ?: "",
            sizeBytes = file.length(),
            coverFile = coverFile
        )
    }

    /** 普通音频：用 MediaMetadataRetriever 读取，并提取内嵌封面 */
    private fun buildAudioItem(file: File): SongItem {
        var title = file.nameWithoutExtension
        var artist = ""
        var album = ""
        var duration = 0
        var bitrate = 0
        var coverFile: File? = null
        runCatching {
            val mmr = MediaMetadataRetriever()
            mmr.setDataSource(file.absolutePath)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { title = it }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { artist = it }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { album = it }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toIntOrNull()?.let { duration = it / 1000 }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()?.let { bitrate = it / 1000 }

            // 提取内嵌封面，缓存成文件供列表显示
            val pic = mmr.embeddedPicture
            if (pic != null && pic.isNotEmpty()) {
                val dir = coverCacheDir().apply { mkdirs() }
                val f = File(dir, "mp3_${file.absolutePath.hashCode().toUInt()}.jpg")
                if (!f.exists() || f.length() == 0L) {
                    runCatching { f.writeBytes(pic) }
                }
                if (f.exists() && f.length() > 0) coverFile = f
            }
            mmr.release()
        }
        return SongItem(
            file = file,
            isNcm = false,
            title = title,
            artist = artist,
            album = album,
            durationSec = duration,
            bitrate = bitrate,
            format = file.extension.lowercase(),
            sizeBytes = file.length(),
            coverFile = coverFile
        )
    }

    /** 封面缓存目录：放在应用缓存下，Compose 可直接读 */
    private var coverDir: File = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "mio_ncm_cover")

    /** 由调用方在初始化时注入，保证封面可读 */
    fun init(context: Context) {
        coverDir = File(context.cacheDir, "ncm_cover").apply { mkdirs() }
    }

    private fun coverCacheDir(): File = coverDir

    /**
     * 扫描输出目录，建立「源文件 → 已解密文件」映射。
     *
     * 之前 decrypted 只存在内存里，退出页面就丢了，
     * 导致重新进入时已解密的歌曲显示为未解密，甚至被重复解密（生成 _1、_2 副本）。
     * 这里直接从磁盘反查，与内存状态解耦。
     */
    fun scanDecrypted(
        ncmItems: List<SongItem>,
        outDir: File
    ): Map<String, File> {
        if (!outDir.isDirectory) return emptyMap()
        val existing = outDir.listFiles { f ->
            f.isFile && (f.extension.equals("mp3", true) || f.extension.equals("flac", true))
        }?.toList().orEmpty()
        if (existing.isEmpty()) return emptyMap()

        // 建索引：去重后的基础名 -> 文件（同名取最新）
        val byBase = HashMap<String, File>()
        for (f in existing.sortedBy { it.lastModified() }) {
            byBase[normalizeBase(f.nameWithoutExtension)] = f
        }

        val result = HashMap<String, File>()
        for (item in ncmItems) {
            if (!item.isNcm) continue
            // ★ 必须先用 sanitizeName 处理标题：
            //   NCM 元数据里的标题可能含 `/`（如「ジェリーフィッシュ / 海月雲ろあ(Cover)」），
            //   而解密时的文件名会把 `/` 换成 `_`，不处理就永远匹配不上。
            //   逐级放宽：标题 → 净化后的标题 → 源文件名
            val keys = linkedSetOf(
                normalizeBase(item.title),
                normalizeBase(sanitizeName(item.title)),
                normalizeBase(item.file.nameWithoutExtension)
            )
            for (k in keys) {
                val hit = byBase[k]
                if (hit != null) {
                    result[item.file.name] = hit
                    break
                }
            }
        }
        return result
    }

    /** 把文件名里不允许的字符替换成下划线（与 NcmDecryptor.dump 的命名规则保持一致） */
    fun sanitizeName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|]"), "_")

    /** 去掉 _1 _2 这类重复后缀，便于匹配 */
    private fun normalizeBase(name: String): String =
        name.replace(Regex("_\\d+$"), "").trim().lowercase()

    /**
     * 批量解密。
     *
     * @return 成功解密出的文件列表
     */
    fun decryptAll(
        items: List<SongItem>,
        outDir: File = outputDir(),
        onItemStart: (SongItem) -> Unit = {},
        onItemProgress: (SongItem, Long, Long) -> Unit = { _, _, _ -> },
        onItemDone: (SongItem, File?, String?) -> Unit = { _, _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): List<File> {
        outDir.mkdirs()
        val results = ArrayList<File>()
        for (item in items) {
            if (isCancelled()) break
            if (!item.isNcm) {
                // 非 NCM 直接视为已完成，无需解密
                onItemDone(item, item.file, null)
                continue
            }
            onItemStart(item)
            val out = runCatching {
                NcmDecryptor.dump(
                    src = item.file,
                    outDir = outDir,
                    onProgress = { done, total -> onItemProgress(item, done, total) },
                    isCancelled = isCancelled
                )
            }
            out.onSuccess { f ->
                if (f != null) {
                    results.add(f)
                    onItemDone(item, f, null)
                } else {
                    onItemDone(item, null, "已取消")
                }
            }.onFailure { e ->
                onItemDone(item, null, e.message ?: "解密失败")
            }
        }
        return results
    }

    /**
     * 把文件打包成 zip。
     *
     * @return 生成的 zip 文件
     */
    /**
     * 把文件打包成 zip。
     *
     * @param onProgress 逐字节进度：(已处理字节, 总字节)，便于大文件时进度条平滑推进
     * @return 生成的 zip 文件
     */
    fun zipFiles(
        files: List<File>,
        zipFile: File,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): File? {
        zipFile.parentFile?.mkdirs()
        if (zipFile.exists()) zipFile.delete()

        val valid = files.filter { it.isFile }
        val totalBytes = valid.sumOf { it.length() }.coerceAtLeast(1)
        var written = 0L
        val buffer = ByteArray(64 * 1024)

        ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
            for (f in valid) {
                if (isCancelled()) {
                    runCatching { zipFile.delete() }
                    return null
                }
                zos.putNextEntry(ZipEntry(f.name))
                f.inputStream().use { input ->
                    while (true) {
                        if (isCancelled()) {
                            runCatching { zipFile.delete() }
                            return null
                        }
                        val n = input.read(buffer)
                        if (n <= 0) break
                        zos.write(buffer, 0, n)
                        written += n
                        onProgress(written, totalBytes)
                    }
                }
                zos.closeEntry()
            }
        }
        onProgress(totalBytes, totalBytes)
        return zipFile
    }

    /** 生成可分享的 content uri */
    fun shareUri(context: Context, file: File): Uri =
        mio.lock.kill.MyFileProvider.getUriForFile(context, file)

    /**
     * 清空目录下的文件。
     *
     * @param onlyAudio true 时只删音频（mp3/flac），false 时删全部文件
     * @return 删除成功的文件数
     */
    fun clearDir(dir: File, onlyAudio: Boolean): Int {
        if (!dir.isDirectory) return 0
        var count = 0
        dir.listFiles()?.forEach { f ->
            if (!f.isFile) return@forEach
            val isAudio = f.extension.equals("mp3", true) || f.extension.equals("flac", true)
            if (onlyAudio && !isAudio) return@forEach
            if (runCatching { f.delete() }.getOrDefault(false)) count++
        }
        return count
    }

    /** 统计目录内容 */
    data class DirStats(val fileCount: Int, val totalBytes: Long, val audioCount: Int)

    fun stats(dir: File): DirStats {
        if (!dir.isDirectory) return DirStats(0, 0L, 0)
        val files = dir.listFiles()?.filter { it.isFile }.orEmpty()
        return DirStats(
            fileCount = files.size,
            totalBytes = files.sumOf { it.length() },
            audioCount = files.count {
                it.extension.equals("mp3", true) || it.extension.equals("flac", true)
            }
        )
    }
}
