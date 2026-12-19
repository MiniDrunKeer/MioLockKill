package dev.stellar.hijack

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.lifecycle.Observer
import roro.stellar.Stellar
import roro.stellar.manager.adb.AdbClient
import roro.stellar.manager.adb.AdbKey
import roro.stellar.manager.adb.AdbMdns
import roro.stellar.manager.adb.AdbPairingClient
import roro.stellar.manager.adb.PreferenceAdbKeyStore
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class Takeover(private val context: Context) {

    companion object {
        private const val HOST = "127.0.0.1"
        private const val SERVER_ENTRY = "roro.stellar.server.StellarService"
        private const val DISCOVER_TIMEOUT_SEC = 25L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val prefs: SharedPreferences = context.getSharedPreferences("adb", Context.MODE_PRIVATE)

    private val key: AdbKey
        get() = AdbKey(PreferenceAdbKeyStore(prefs), "stellar")

    fun pair(code: String, manualPort: Int?, onLog: (String) -> Unit, onDone: (Boolean) -> Unit) {
        thread(name = "adb-pairing") { onDone(pairSync(code, manualPort, onLog)) }
    }

    fun pairSync(code: String, manualPort: Int?, onLog: (String) -> Unit): Boolean {
        val started = System.currentTimeMillis()
        val port = manualPort ?: run {
            onLog("正在发现配对服务（需打开配对码窗口）…")
            discover(AdbMdns.TLS_PAIRING, onLog)
        }
        if (port == null) {
            onLog("配对服务没找到。请确保打开了配对码窗口")
            return false
        }
        onLog("配对端口 $port，开始握手（已耗时 ${System.currentTimeMillis() - started}ms）")
        return try {
            AdbPairingClient(HOST, port, code, key).use { client ->
                val result = client.start()
                onLog(if (result) "配对成功" else "配对失败，多半是配对码不对")
                result
            }
        } catch (e: Throwable) {
            onLog("配对异常 $e")
            false
        }
    }

    fun hijack(manualPort: Int?, onLog: (String) -> Unit, onDone: (Boolean) -> Unit) {
        thread(name = "adb-hijack") {
            val started = System.currentTimeMillis()
            val port = manualPort ?: run {
                onLog("正在发现无线调试服务（需回到无线调试首页）…")
                discover(AdbMdns.TLS_CONNECT, onLog)
            }
            if (port == null) {
                onLog("无线调试端口没找到")
                onDone(false)
                return@thread
            }

            onLog("adb 端口 $port，连接中（已耗时 ${System.currentTimeMillis() - started}ms）")

            try {
                var hasError = false
                AdbClient(HOST, port, key).use { client ->
                    client.connect()
                    onLog("已连上 adb")

                    val apkPath = context.applicationInfo.sourceDir
                    val pkg = context.packageName
                    
                    onLog("pkg=$pkg")
                    onLog("apkPath=$apkPath")

                    // ★ 核心：直接把脚本转成 Base64
                    val b64 = Base64.encodeToString(
                        buildScript().toByteArray(Charsets.UTF_8),
                        Base64.NO_WRAP
                    )
                    onLog("开始直接执行 Base64 脚本（长度=${b64.length}）")

                    // ★ 管道给 sh -s，将包名和路径作为参数传给 sh
                    // 注意：必须用双引号包裹参数防止带空格路径断裂
                    val cmd = "echo '$b64' | base64 -d | sh -s \"$pkg\" \"$apkPath\""

                    client.shellCommand(cmd) { bytes ->
                        val text = String(bytes).trim()
                        if (text.isNotEmpty()) {
                            onLog(text)
                            if (text.contains("ERROR", ignoreCase = true)) hasError = true
                        }
                    }
                }

                if (hasError) {
                    onLog("接管失败")
                    onDone(false)
                } else {
                    Thread.sleep(500)
                    onDone(true)
                }
            } catch (e: Throwable) {
                onLog("执行异常 $e")
                onDone(false)
            }
        }
    }

    fun activateRoot(onLog: (String) -> Unit, onDone: (Boolean) -> Unit) {
        thread(name = "root-activate") {
            val script = File(context.cacheDir, "activate.sh")
            script.writeText(buildScript())
            try {
                val apkPath = context.applicationInfo.sourceDir
                val proc = ProcessBuilder("su", "-c", "sh " + script.absolutePath + " " + context.packageName + " \"" + apkPath + "\"")
                    .redirectErrorStream(true)
                    .start()
                thread {
                    proc.inputStream.bufferedReader().forEachLine { if (it.isNotBlank()) onLog(it) }
                }
                val rc = proc.waitFor()
                onLog("root 激活退出码 $rc")
                onDone(rc == 0)
            } catch (e: IOException) {
                onLog("没有 root：${e.message}")
                onDone(false)
            }
        }
    }

    fun exportAdbScript(onLog: (String) -> Unit): String? {
        val dir = context.getExternalFilesDir(null) ?: return null
        val script = File(dir, "activate.sh")
        script.writeText(buildScript())
        onLog("激活脚本已导出 ${script.absolutePath}")
        onLog("请在终端执行：adb shell sh ${script.absolutePath} ${context.packageName} \"${context.applicationInfo.sourceDir}\"")
        return script.absolutePath
    }

    private fun buildScript(): String {
        return "killall -9 stellar_daemon 2>/dev/null\n" +
                "kill -9 \$(pidof stellar_server) 2>/dev/null\n" +
                "sleep 1\n" +
                "ME=\"\$1\"\n" +
                "APK=\"\$2\"\n" +
                "echo my apk \$APK\n" +
                "if [ -z \"\$APK\" ]; then echo 'ERROR: apk not found'; exit 1; fi\n" +
                // ★ 关键：必须加上 </dev/null >/dev/null 2>&1
                // 如果不加，后台的 app_process 会继承 adb shell 的管道并一直输出，
                // 导致 client.shellCommand 一直等不到 EOF，UI 就会一直卡在“执行中”。
                "CLASSPATH=\"\$APK\" STELLAR_MANAGER_PACKAGE=\"\$ME\" nohup /system/bin/app_process /system/bin --nice-name=stellar_server $SERVER_ENTRY </dev/null >/dev/null 2>&1 &\n" +
                "i=0\n" +
                "while [ \$i -lt 20 ]; do\n" +
                "  PID=\$(pidof stellar_server)\n" +
                "  [ -n \"\$PID\" ] && break\n" +
                "  sleep 0.5\n" +
                "  i=\$((i+1))\n" +
                "done\n" +
                "if [ -z \"\$PID\" ]; then echo 'ERROR: server died'; exit 1; fi\n" +
                "echo my server pid \$PID\n" +
                "echo hijack done"
    }

    fun stopServer(onLog: (String) -> Unit): Boolean {
        onLog("正在向 Stellar 服务发送退出指令...")
        return try {
            val binder = Stellar.binder
            if (binder == null) {
                onLog("停止失败：binder 为空")
                return false
            }
            val data = android.os.Parcel.obtain()
            val reply = android.os.Parcel.obtain()
            try {
                val code = 10003 // BINDER_TRANSACTION_exit
                data.writeInterfaceToken("com.stellar.server.IStellarService")
                val success = binder.transact(code, data, reply, 0)
                if (success) {
                    reply.readException()
                    val deadline = System.currentTimeMillis() + 3000
                    while (Stellar.pingBinder() && System.currentTimeMillis() < deadline) Thread.sleep(100)
                    val dead = !Stellar.pingBinder()
                    onLog(if (dead) "服务已成功退出" else "服务仍在运行")
                    dead
                } else false
            } catch (e: android.os.DeadObjectException) {
                onLog("服务已成功退出（Binder 已断开）")
                true
            } catch (e: Throwable) {
                onLog("停止异常：${e.message}")
                false
            } finally {
                data.recycle()
                reply.recycle()
            }
        } catch (e: Throwable) {
            onLog("外层异常: ${e.message}")
            false
        }
    }

    fun discover(type: String, onLog: (String) -> Unit = {}): Int? {
        val latch = CountDownLatch(1)
        val found = intArrayOf(-1)
        val ref = arrayOfNulls<AdbMdns>(1)
        mainHandler.post {
            ref[0] = AdbMdns(context, type, Observer { port ->
                if (port in 1..65535 && found[0] == -1) {
                    found[0] = port
                    latch.countDown()
                }
            }, onMaxRefresh = null, onStatusUpdate = { onLog(it) })
            ref[0]?.start()
        }
        try {
            latch.await(DISCOVER_TIMEOUT_SEC, TimeUnit.SECONDS)
        } finally {
            mainHandler.post { ref[0]?.destroy() }
        }
        return found[0].takeIf { it in 1..65535 }
    }
}