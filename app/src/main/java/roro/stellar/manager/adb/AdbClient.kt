package roro.stellar.manager.adb

import android.util.Log
import roro.stellar.manager.adb.AdbProtocol.ADB_AUTH_RSAPUBLICKEY
import roro.stellar.manager.adb.AdbProtocol.ADB_AUTH_SIGNATURE
import roro.stellar.manager.adb.AdbProtocol.ADB_AUTH_TOKEN
import roro.stellar.manager.adb.AdbProtocol.A_AUTH
import roro.stellar.manager.adb.AdbProtocol.A_CLSE
import roro.stellar.manager.adb.AdbProtocol.A_CNXN
import roro.stellar.manager.adb.AdbProtocol.A_MAXDATA
import roro.stellar.manager.adb.AdbProtocol.A_OKAY
import roro.stellar.manager.adb.AdbProtocol.A_OPEN
import roro.stellar.manager.adb.AdbProtocol.A_STLS
import roro.stellar.manager.adb.AdbProtocol.A_STLS_VERSION
import roro.stellar.manager.adb.AdbProtocol.A_VERSION
import roro.stellar.manager.adb.AdbProtocol.A_WRTE
import roro.stellar.manager.compat.BuildUtils
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.net.ssl.SSLSocket

private const val TAG = "AdbClient"
private const val CONNECT_TIMEOUT_MILLIS = 3_000
private const val AUTH_TIMEOUT_MILLIS = 5_000

class AdbClient(private val host: String, private val port: Int, private val key: AdbKey) : Closeable {

    private lateinit var socket: Socket
    private lateinit var plainInputStream: DataInputStream
    private lateinit var plainOutputStream: DataOutputStream

    private var useTls = false

    private lateinit var tlsSocket: SSLSocket
    private lateinit var tlsInputStream: DataInputStream
    private lateinit var tlsOutputStream: DataOutputStream

    private val inputStream get() = if (useTls) tlsInputStream else plainInputStream
    private val outputStream get() = if (useTls) tlsOutputStream else plainOutputStream

    /**
     * 建立连接并完成握手 / 认证。
     *
     * 协议流程（无线调试，Android 11+）：
     *   1. 我们发 CNXN(host::)
     *   2. adbd 回 STLS，要求升级 TLS
     *   3. 我们发 STLS 并完成 TLS 握手
     *   4. **TLS 之后 adbd 会再发 AUTH(token)** —— 必须再签名一次
     *   5. 签名通过回 CNXN，连接就绪
     *
     * 原实现在第 3 步之后直接跳到"检查 CNXN"，把第 4 步的 AUTH 当成错误，
     * 所以会出现"配对成功但连不上"。这里把 TLS 和认证拆成两个独立阶段。
     *
     * 每一步都记录到 [handshakeLog]，失败时可直接展示给用户排查。
     */
    fun connect() {
        handshakeLog.clear()
        step("连接 $host:$port")
        socket = Socket()
        socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS)
        socket.tcpNoDelay = true
        socket.soTimeout = AUTH_TIMEOUT_MILLIS
        plainInputStream = DataInputStream(socket.getInputStream())
        plainOutputStream = DataOutputStream(socket.getOutputStream())
        step("TCP 已连接")

        write(A_CNXN, A_VERSION, A_MAXDATA, "host::")
        var message = read()
        step("收到 ${cmdName(message.command)} arg0=${message.arg0}")

        // ---------- 阶段一：TLS 升级 ----------
        if (message.command == A_STLS) {
            if (!BuildUtils.atLeast29) {
                throw AdbException("当前系统版本过低，不支持无线调试的 TLS 连接")
            }
            write(A_STLS, A_STLS_VERSION, 0)
            val sslContext = key.sslContext
            tlsSocket = sslContext.socketFactory
                .createSocket(socket, host, port, true) as SSLSocket
            tlsSocket.soTimeout = AUTH_TIMEOUT_MILLIS
            tlsSocket.startHandshake()
            tlsInputStream = DataInputStream(tlsSocket.inputStream)
            tlsOutputStream = DataOutputStream(tlsSocket.outputStream)
            useTls = true
            step("TLS 握手完成")

            // TLS 之后 adbd 会重新发起 AUTH
            message = read()
            step("TLS 后收到 ${cmdName(message.command)} arg0=${message.arg0}")
        }

        // ---------- 阶段二：RSA 签名认证 ----------
        if (message.command == A_AUTH) {
            if (message.arg0 != ADB_AUTH_TOKEN) {
                throw AdbException("AUTH 类型异常：期望 TOKEN($ADB_AUTH_TOKEN)，实际 ${message.arg0}")
            }
            val token = message.data
            if (token == null || token.isEmpty()) {
                throw AdbException("AUTH token 为空，无法完成签名")
            }
            step("收到认证挑战，长度 ${token.size}")

            val sign = runCatching { key.sign(token) }.getOrElse { e ->
                throw AdbException(
                    "签名失败：${e.javaClass.simpleName}: ${e.message}\n" +
                        "通常是 AndroidKeyStore 中的密钥不可用，尝试关闭再重新打开无线调试后重试"
                )
            }
            write(A_AUTH, ADB_AUTH_SIGNATURE, 0, sign)
            message = read()
            step("签名后收到 ${cmdName(message.command)}")

            // 设备不认这个密钥时，会要求上报公钥（需要用户在设备上确认）
            if (message.command != A_CNXN) {
                write(A_AUTH, ADB_AUTH_RSAPUBLICKEY, 0, key.adbPublicKey)
                step("已上报公钥，等待设备确认")
                message = read()
                step("上报公钥后收到 ${cmdName(message.command)}")
            }
        }

        // ---------- 结果 ----------
        if (message.command != A_CNXN) {
            throw AdbException(
                "握手未完成：期望 CNXN($A_CNXN)，实际 ${cmdName(message.command)}"
            )
        }

        socket.soTimeout = 0
        if (useTls) tlsSocket.soTimeout = 0
        step("连接就绪${if (useTls) "（TLS）" else ""}")
    }

    /** 握手过程记录，失败时用于展示给用户 */
    val handshakeLog = mutableListOf<String>()

    private fun step(s: String) {
        handshakeLog += s
        Log.d(TAG, s)
    }

    private fun cmdName(cmd: Int): String = when (cmd) {
        A_CNXN -> "CNXN"
        A_AUTH -> "AUTH"
        A_STLS -> "STLS"
        A_OPEN -> "OPEN"
        A_OKAY -> "OKAY"
        A_WRTE -> "WRTE"
        A_CLSE -> "CLSE"
        else -> "0x%08x".format(cmd)
    }

    fun shellCommand(command: String, listener: ((ByteArray) -> Unit)?) {
        val localId = 1
        write(A_OPEN, localId, 0, "shell:$command")

        var message = read()
        when (message.command) {
            A_OKAY -> {
                while (true) {
                    message = read()
                    val remoteId = message.arg0
                    if (message.command == A_WRTE) {
                        if (message.data_length > 0) {
                            listener?.invoke(message.data!!)
                        }
                        write(A_OKAY, localId, remoteId)
                    } else if (message.command == A_CLSE) {
                        write(A_CLSE, localId, remoteId)
                        break
                    } else {
                        error("不是 A_WRTE 或 A_CLSE")
                    }
                }
            }
            A_CLSE -> {
                val remoteId = message.arg0
                write(A_CLSE, localId, remoteId)
            }
            else -> {
                error("不是 A_OKAY 或 A_CLSE")
            }
        }
    }

    fun root(listener: ((ByteArray) -> Unit)?) {
        val localId = 1
        write(A_OPEN, localId, 0, "root:")

        var message = read()
        when (message.command) {
            A_OKAY -> {
                while (true) {
                    message = read()
                    val remoteId = message.arg0
                    if (message.command == A_WRTE) {
                        if (message.data_length > 0) {
                            listener?.invoke(message.data!!)
                        }
                        write(A_OKAY, localId, remoteId)
                    } else if (message.command == A_CLSE) {
                        write(A_CLSE, localId, remoteId)
                        break
                    } else {
                        error("不是 A_WRTE 或 A_CLSE")
                    }
                }
            }

            else -> {
                Log.e(TAG, "不是A_OKAY响应")
                error("不是 A_OKAY")
            }
        }
    }

    fun tcpip(port: Int, listener: ((ByteArray) -> Unit)?) {
        val localId = 1
        write(A_OPEN, localId, 0, "tcpip:$port")

        var message = read()
        when (message.command) {
            A_OKAY -> {
                while (true) {
                    message = read()
                    val remoteId = message.arg0
                    if (message.command == A_WRTE) {
                        if (message.data_length > 0) {
                            listener?.invoke(message.data!!)
                        }
                        write(A_OKAY, localId, remoteId)
                    } else if (message.command == A_CLSE) {
                        write(A_CLSE, localId, remoteId)
                        break
                    } else {
                        error("不是 A_WRTE 或 A_CLSE")
                    }
                }
            }

            else -> {
                Log.e(TAG, "not A_OKAY")
                error("不是 A_OKAY")
            }
        }
    }

    private fun write(command: Int, arg0: Int, arg1: Int, data: ByteArray? = null) = write(
        AdbMessage(command, arg0, arg1, data)
    )

    private fun write(command: Int, arg0: Int, arg1: Int, data: String) = write(
        AdbMessage(
            command,
            arg0,
            arg1,
            data
        )
    )

    private fun write(message: AdbMessage) {
        outputStream.write(message.toByteArray())
        outputStream.flush()
        Log.d(TAG, "写入 ${message.toStringShort()}")
    }

    private fun read(): AdbMessage {
        val buffer = ByteBuffer.allocate(AdbMessage.HEADER_LENGTH).order(ByteOrder.LITTLE_ENDIAN)

        inputStream.readFully(buffer.array(), 0, 24)

        val command = buffer.int
        val arg0 = buffer.int
        val arg1 = buffer.int
        val dataLength = buffer.int
        val checksum = buffer.int
        val magic = buffer.int
        
        val data: ByteArray?
        if (dataLength >= 0) {
            data = ByteArray(dataLength)
            inputStream.readFully(data, 0, dataLength)
        } else {
            data = null
        }
        
        val message = AdbMessage(command, arg0, arg1, dataLength, checksum, magic, data)
        message.validateOrThrow()
        Log.d(TAG, "读取 ${message.toStringShort()}")
        return message
    }

    override fun close() {
        runCatching { plainInputStream.close() }
        runCatching { plainOutputStream.close() }
        runCatching { socket.close() }

        if (useTls) {
            runCatching { tlsInputStream.close() }
            runCatching { tlsOutputStream.close() }
            runCatching { tlsSocket.close() }
        }
    }
}

