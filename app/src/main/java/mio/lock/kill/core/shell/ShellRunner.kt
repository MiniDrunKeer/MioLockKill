package mio.lock.kill.core.shell

import android.content.Context
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import java.io.File

/**
 * 统一命令执行入口 —— 一律走 libstellar.so。
 *
 * ## 为什么统一到 so
 *
 * 之前三条通道并存：
 *   - root：`su -c`（每次约 70ms，还要处理授权弹窗）
 *   - adb/shell：`su 2000 -c`（实测上下文是 u:r:ksu:s0，看不到别的应用）
 *   - stellar：`Stellar.newProcess`（依赖 App 进程活着）
 *
 * 混用导致两个问题：
 *   1. 同一条命令在不同通道下权限不同，行为不一致
 *   2. Stellar 服务一旦断开，所有功能集体失效
 *
 * libstellar.so 是独立可执行文件，由它 fork 出常驻的 stellar_server，
 * 拿到的就是标准 shell(2000)/u:r:shell:s0 上下文 ——
 * 这正好是能看见并击杀其它应用守护脚本的身份，而且不依赖 App 进程存活。
 *
 * 所以这里统一成：
 *   - 有 libstellar.so → 直接用它（首选）
 *   - 没有 → 才退回 su，保证不会彻底不能用
 */
object ShellRunner {

    private const val TAG = "ShellRunner"

    /** so 的文件名（放在 nativeLibraryDir 里） */
    private const val SO_NAME = "libstellar.so"

    @Volatile
    private var cachedSoPath: String? = null
    @Volatile
    private var cachedServerPid: Int = 0
    @Volatile
    private var lastStartAt: Long = 0L

    /** 启动节流：同一秒内不重复拉 */
    private const val START_THROTTLE_MS = 3000L

    // ============================================================
    // 路径与状态
    // ============================================================

    /** libstellar.so 的绝对路径；找不到返回 null */
    fun soPath(context: Context): String? {
        cachedSoPath?.let { return it }
        val p = File(context.applicationInfo.nativeLibraryDir, SO_NAME).absolutePath
        val ok = File(p).exists()
        AppLogger.i(TAG, "so 路径=$p 存在=$ok")
        if (ok) cachedSoPath = p
        return if (ok) p else null
    }

    /** stellar_server 是否在跑 */
    fun isServerRunning(context: Context): Boolean {
        val pid = serverPid()
        return pid > 0
    }

    /**
     * 找 stellar_server 进程的 PID。
     *
     * 直接扫 /proc，不依赖 pidof（部分 ROM 上 pidof 对这个名字不稳）。
     */
    fun serverPid(): Int {
        cachedServerPid.takeIf { it > 0 && File("/proc/$it").exists() }?.let { return it }

        val out = runCatching {
            Exec.raw(
                "for p in /proc/[0-9]*; do " +
                    "n=\$(timeout 1 cat \$p/comm 2>/dev/null) || continue; " +
                    "case \"\$n\" in stellar_server) echo \${p#/proc/}; break;; esac; " +
                    "done"
            )
        }.getOrNull().orEmpty()

        val pid = out.lineSequence().firstOrNull()?.trim()?.toIntOrNull() ?: 0
        cachedServerPid = pid
        return pid
    }

    // ============================================================
    // 启动服务
    // ============================================================

    /**
     * 确保 stellar_server 在跑。
     *
     * 用 libstellar.so --apk=<本应用 apk> 启动，
     * 它会自己 fork 出常驻服务，并持有 Binder。
     */
    fun ensureServer(context: Context): Boolean {
        if (isServerRunning(context)) return true

        val now = System.currentTimeMillis()
        if (now - lastStartAt < START_THROTTLE_MS) return false
        lastStartAt = now

        val so = soPath(context) ?: run {
            AppLogger.e(TAG, "找不到 " + SO_NAME + "，无法启动")
            return false
        }

        val apk = context.applicationInfo.sourceDir
        val dir = File(so).parent.orEmpty()

        // 关键：以 shell(2000) 身份启动 so。
        // 实测 libstellar.so 会派生 stellar_server，
        // 但派生出来的进程身份取决于启动者：
        //   root 启动 → uid=0    u:r:ksu:s0     （看不到应用进程）
        //   shell 启动 → uid=2000 u:r:shell:s0  （能看见并击杀对方脚本）
        // 我们要的是后者，所以先 su 2000 再跑 so。
        val cmd = buildString {
            append("LIBDIR=\"").append(dir).append("\"; ")
            append("if [ ! -f \"\$LIBDIR/libc++_shared.so\" ]; then ")
            append("  T=/data/local/tmp/.stl_lib; mkdir -p \$T 2>/dev/null; ")
            append("  cd \$T && unzip -o -q \"").append(apk).append("\" ")
            append("'lib/arm64-v8a/libc++_shared.so' >/dev/null 2>&1; ")
            append("  [ -f \"\$T/lib/arm64-v8a/libc++_shared.so\" ] && ")
            append("  cp -f \"\$T/lib/arm64-v8a/libc++_shared.so\" \"\$T/\" 2>/dev/null; ")
            append("  [ -f \"\$T/libc++_shared.so\" ] && LIBDIR=\"\$T:\$LIBDIR\"; ")
            append("fi; ")
            append("chmod 755 \"").append(so).append("\" 2>/dev/null; ")
            append("STELLAR_MANAGER_PACKAGE=\"").append(context.packageName).append("\" ")
            append("LD_LIBRARY_PATH=\"\$LIBDIR:/system/lib64:/system/lib\" ")
            append("\"").append(so).append("\" --apk=\"").append(apk).append("\" ")
            append("> /data/local/tmp/.stl_server.log 2>&1; echo STARTED")
        }

        // 优先用 shell 身份；失败再退回 root
        var out = runCatching { Exec.rawAsShell("su 2000 -c " + shellQuote(cmd)) }.getOrNull()
        if (out?.contains("STARTED") != true) {
            AppLogger.w(TAG, "shell 身份启动失败，退回 root")
            out = runCatching { Exec.raw(cmd) }.getOrNull()
        }
        AppLogger.w(TAG, "启动 so: " + out?.take(80))

        Thread.sleep(1500)
        cachedServerPid = 0
        val ok = isServerRunning(context)
        AppLogger.w(TAG, "启动结果 running=" + ok + " pid=" + cachedServerPid)
        return ok
    }

    /** 单引号包裹 */
    private fun shellQuote(s: String): String =
        "'" + s.replace("'", "'\\''") + "'"

    // ============================================================
    // 执行
    // ============================================================

    /**
     * 执行一条命令，返回 stdout。
     *
     * 走 so 的方式：让 stellar_server 起一个 sh 子进程。
     * 这样拿到的身份是 shell(2000) / u:r:shell:s0，
     * 和 latools 的脚本完全对等 —— 同 UID 之间才能互杀。
     */
    /**
     * 执行一条命令。
     *
     * 为什么要改成「su 2000 起一次性 sh」：
     *
     *   libstellar.so 起来的 stellar_server 虽然能跑，
     *   但它把 Binder 投递给 App 需要走 Stellar 自己的投递链路
     *   （按 manifest meta-data / Provider 逐个 UID 发），
     *   我们在 App 外部启动的服务，这条投递链路走不通 ——
     *   实测服务日志里从来没有针对本 App uid 的 sendBinder 记录，
     *   于是 App 侧 pingBinder() 永远是 false，所有命令都失败。
     *
     *   而 we 真正需要的是「shell 身份的命令执行」，
     *   不必非要经过 Binder。直接 su 2000 起一个 sh 就够了：
     *     - 身份是 uid=2000，能看见并击杀同 UID 的其它脚本
     *     - 进程用完即退，不留常驻进程
     *     - 不依赖 App 内 Binder，App 被杀也能用
     */
    fun exec(context: Context, command: String): String? {
        // 首选：shell 身份直接跑
        execAsShell(command)?.let { return it }
        // 兜底：root
        return execViaSu(command)
    }

    /** 以 shell(2000) 身份执行（su 2000 -c） */
    private fun execAsShell(command: String): String? = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("su", "2000", "-c", command))
        val out = p.inputStream.bufferedReader().readText()
        val err = p.errorStream.bufferedReader().readText()
        p.waitFor()
        val r = if (out.isBlank()) err else out
        r.trim().takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** 通过 stellar_server 起子进程执行 */
    private fun execViaSo(context: Context, command: String): String? = runCatching {
        val cls = Class.forName("roro.stellar.Stellar")
        val ping = cls.getMethod("pingBinder").invoke(null) as? Boolean ?: false
        if (!ping) {
            AppLogger.w(TAG, "stellar binder 未就绪")
            return null
        }
        val newProcess = cls.getMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            Array<String>::class.java
        )
        val apk = context.applicationInfo.sourceDir
        val proc = newProcess.invoke(
            null,
            arrayOf("sh", "-c", command),
            null,
            null
        ) ?: return null

        val p = proc as Process
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        out.trim()
    }.getOrElse {
        AppLogger.e(TAG, "so 执行失败: ${it.message}")
        null
    }

    /** 最后的兜底 */
    private fun execViaSu(command: String): String? = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        out.trim()
    }.getOrNull()

    // ============================================================
    // 内部：不带上下文的原始执行（用于自举）
    // ============================================================

    /**
     * 还没拿到 shell 身份时用的自举执行。
     *
     * 只用于「探测 so 路径」「启动服务器」这类必须在外部完成的动作，
     * 业务命令一律走 exec()。
     */
    internal object Exec {
        fun raw(cmd: String): String? = runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor()
            out.trim()
        }.getOrNull()

        /**
         * 自举执行（需要 root 帮我们降权到 shell）。
         *
         * 注意不要在 cmd 里再套 su：调用方已经写好 "su 2000 -c '...'"，
         * 这里只用 root 身份把它跑起来。
         */
        fun rawAsShell(cmd: String): String? = runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            val out = p.inputStream.bufferedReader().readText()
            val err = p.errorStream.bufferedReader().readText()
            p.waitFor()
            if (out.isBlank()) err else out.trim()
        }.getOrNull()
    }
}
