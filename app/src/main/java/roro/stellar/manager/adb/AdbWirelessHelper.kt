package roro.stellar.manager.adb

import java.net.InetSocketAddress
import java.net.Socket

// 无线调试的端口判断、连通探测和端口切换，纯 Socket 层，不依赖 ADB 协议。
object AdbWirelessHelper {

    // 尝试连一下 host:port，200ms 内连上就算通。
    private fun tryConnect(host: String, port: Int): Boolean = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 200)
        }
        true
    }.getOrDefault(false)

    // 依次试传入的 host、::1、127.0.0.1。
    private fun probe(host: String, port: Int): Boolean {
        if (tryConnect(host, port)) return true
        if (tryConnect("::1", port)) return true
        if (host == "127.0.0.1") return true
        return tryConnect("127.0.0.1", port)
    }

    // 判断是否需要换端口。
    // 返回 first = 是否需要切换，second = 最终要用的端口。
    // request 为 false 时不动端口；目标端口不在 1..65535 或与原端口相同也不动。
    fun shouldChangePort(current: Int, request: Int, enabled: Boolean): Pair<Boolean, Int> {
        if (!enabled) return false to current
        if (request !in 1..65535) return false to current
        val need = current != request
        return need to request
    }

    // 端口是否已经可以连上。
    fun waitPortReady(
        host: String,
        port: Int,
        timeoutMs: Long = 3000,
        onLog: (String) -> Unit = {}
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (probe(host, port)) return true
            Thread.sleep(200)
        }
        onLog("端口 $port 等待超时")
        return false
    }

    // 本机能不能连到指定 host，连不上就退回回环地址。
    fun resolveReachableHost(port: Int, preferred: String = "127.0.0.1"): String {
        if (probe(preferred, port)) return preferred
        if (probe("127.0.0.1", port)) return "127.0.0.1"
        if (probe("::1", port)) return "::1"
        return preferred
    }

    // 用 adb 命令把 adbd 切到 tcp 模式并指定端口，再等端口就绪。
    fun switchTcpipPort(
        host: String,
        fromPort: Int,
        toPort: Int,
        key: AdbKey,
        timeoutMs: Int = 3000,
        onLog: (String) -> Unit = {}
    ): Boolean {
        val ok = runCatching {
            AdbClient(host, fromPort, key).use { client ->
                client.connect()
                val out = StringBuilder()
                client.shellCommand("setprop service.adb.tcp.port $toPort; stop adbd; start adbd") {
                    out.append(String(it))
                }
                onLog(out.toString().trim())
            }
            true
        }.getOrDefault(false)

        if (!ok) {
            onLog("切换到端口 $toPort 失败")
            return false
        }
        return waitPortReady(host, toPort, timeoutMs.toLong(), onLog)
    }

    // 检查当前连接是否有 adb 权限，能正常执行 shell 就算有。
    fun hasAdbPermission(
        host: String,
        port: Int,
        key: AdbKey,
        onLog: (String) -> Unit = {}
    ): Boolean = runCatching {
        AdbClient(host, port, key).use { client ->
            client.connect()
            val out = StringBuilder()
            client.shellCommand("echo ok") { out.append(String(it)) }
            onLog(out.toString().trim())
            out.contains("ok")
        }
    }.getOrDefault(false)
}
