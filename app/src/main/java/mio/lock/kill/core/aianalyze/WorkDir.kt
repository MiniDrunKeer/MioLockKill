package mio.lock.kill.core.aianalyze

import java.io.File

object WorkDir {

    private const val ROOT = "/storage/emulated/0/MioLockKill"

    val root: File get() = File(ROOT)

    fun ensure(): File {
        val f = File(ROOT)
        if (!f.exists()) f.mkdirs()
        return f
    }

    /** 校验路径是否在工作目录内，返回规范化 File，越界抛异常 */
    fun resolve(path: String): File {
        val rootCanonical = root.canonicalFile
        val target = if (path.startsWith("/")) File(path) else File(root, path)
        val targetCanonical = target.canonicalFile
        if (!targetCanonical.path.startsWith(rootCanonical.path)) {
            throw SecurityException("路径越界: $path")
        }
        return targetCanonical
    }

    fun resolveRelative(path: String): String {
        val rootPath = root.canonicalFile.path
        val target = resolve(path).path
        return target.removePrefix("$rootPath/").removePrefix(rootPath)
    }
}
