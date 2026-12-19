package roro.stellar.manager.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.lifecycle.Observer
import roro.stellar.manager.compat.LocalNetwork
import java.io.IOException
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.util.concurrent.Executors

@RequiresApi(Build.VERSION_CODES.R)
class AdbMdns(
    context: Context,
    private val serviceType: String,
    private val observer: Observer<Int>,
    private val onMaxRefresh: (() -> Unit)? = null,
    private val onStatusUpdate: ((String) -> Unit)? = null,
    private val maxRefreshCount: Int = MAX_REFRESH_COUNT,
    private val onPermissionRequired: (() -> Unit)? = null
) {

    private val appContext: Context = context.applicationContext

    @Volatile
    private var registered = false
    @Volatile
    private var running = false
    @Volatile
    private var pendingRestart = false
    @Volatile
    private var startFailedRetryCount = 0
    @Volatile
    private var refreshCount = 0
    @Volatile
    private var serviceFound = false
    @Volatile
    private var resolving = false
    private var serviceName: String? = null
    private var listener: DiscoveryListener? = null
    private val nsdManager: NsdManager = context.getSystemService(NsdManager::class.java)

    private var executor = Executors.newSingleThreadExecutor()

    private val mainHandler = Handler(Looper.getMainLooper())

    private val refreshRunnable = object : Runnable {
        override fun run() {
            if (!running) return

            if (serviceFound) return

            if (refreshCount >= maxRefreshCount) {
                Log.d(TAG, "搜索次数已达上限，自动停止")
                stop()
                onMaxRefresh?.invoke()
                return
            }

            if (registered && !pendingRestart && !serviceFound && !resolving) {
                refreshCount++
                Log.d(TAG, "刷新服务发现 (第${refreshCount}次刷新)")
                pendingRestart = true
                try {
                    listener?.let { nsdManager.stopServiceDiscovery(it) }
                } catch (e: Exception) {
                    Log.e(TAG, "停止服务发现失败", e)
                    pendingRestart = false
                }
            }

            mainHandler.postDelayed(this, CHECK_INTERVAL_MILLIS)
        }
    }

    fun start() {
        if (running) return

        if (!LocalNetwork.hasAccess(appContext)) {
            Log.e(TAG, "缺少 ACCESS_LOCAL_NETWORK 权限，停止服务发现")
            onPermissionRequired?.invoke()
            return
        }

        running = true
        startFailedRetryCount = 0
        refreshCount = 0
        serviceFound = false
        resolving = false

        if (executor.isShutdown) {
            executor = Executors.newSingleThreadExecutor()
        }

        onStatusUpdate?.invoke("正在启动服务发现...")
        startDiscoveryInternal()
        mainHandler.postDelayed(refreshRunnable, INITIAL_DELAY_MILLIS)
    }

    private fun startDiscoveryInternal() {
        if (!running || registered) return

        try {
            listener = DiscoveryListener(this)
            nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
            Log.d(TAG, "启动服务发现: $serviceType")
        } catch (e: Exception) {
            Log.e(TAG, "启动服务发现失败", e)
            scheduleRetryStart()
        }
    }

    private fun scheduleRetryStart() {
        if (!running) return
        if (startFailedRetryCount >= MAX_START_RETRY) {
            Log.e(TAG, "启动服务发现重试次数已达上限")
            return
        }
        startFailedRetryCount++
        Log.d(TAG, "将在 ${RETRY_DELAY_MILLIS}ms 后重试启动 (第 $startFailedRetryCount 次)")
        mainHandler.postDelayed({
            if (running && !registered) {
                startDiscoveryInternal()
            }
        }, RETRY_DELAY_MILLIS)
    }

    fun stop() {
        if (!running) return
        running = false
        mainHandler.removeCallbacks(refreshRunnable)
        if (registered) {
            try {
                listener?.let { nsdManager.stopServiceDiscovery(it) }
            } catch (e: Exception) {
                Log.e(TAG, "停止服务发现失败", e)
            }
        }
        listener = null
        registered = false
        pendingRestart = false
    }

    fun destroy() {
        stop()
        executor.shutdown()
    }

    private fun onDiscoveryStart() {
        registered = true
    }

    private fun onDiscoveryStop() {
        registered = false
        if (pendingRestart && running) {
            pendingRestart = false
            mainHandler.postDelayed({
                if (running && !registered) {
                    startDiscoveryInternal()
                }
            }, RESTART_DELAY_MILLIS)
        }
    }

    @Suppress("DEPRECATION")
    private fun onServiceFound(info: NsdServiceInfo) {
        resolving = true
        nsdManager.resolveService(info, ResolveListener(this))
    }

    private fun onServiceLost(info: NsdServiceInfo) {
        if (info.serviceName == serviceName) observer.onChanged(-1)
    }

    @Suppress("DEPRECATION")
    /**
     * 服务解析完成回调。
     *
     * 原实现在这里做了一次"端口是否被占用"的过滤，但判定完全是反的：
     *   isPortAvailable() 返回 true 实际表示"端口被占用"，
     *   而调用处 `if (portAvailable)` 只有在端口被占用时才继续，
     *   等于把正常的服务丢弃。
     *
     * 旧版 adbd 监听 localhost，本机 127.0.0.1:port 绑定会失败 → 返回 true → 恰好能通过；
     * Android 15+ 的 adbd 监听 0.0.0.0/IPv6，127.0.0.1 绑定会成功 → 返回 false → 服务被丢弃，
     * 表现为"搜不到无线调试服务"。
     *
     * 正确做法：不做端口占用过滤，只校验服务确实来自本机。
     */
    private fun onServiceResolved(resolvedService: NsdServiceInfo) {
        if (!running) return

        executor.execute {
            try {
                val hostAddr = resolvedService.host?.hostAddress
                if (hostAddr.isNullOrBlank()) {
                    recordFailure("服务 ${resolvedService.serviceName} 解析到的地址为空")
                    return@execute
                }

                val isLocalService = isLocalAddress(hostAddr)
                Log.d(TAG, "isLocalService=$isLocalService host=$hostAddr port=${resolvedService.port}")

                if (!isLocalService) {
                    recordFailure(
                        "服务 ${resolvedService.serviceName} 来自 $hostAddr，不是本机地址"
                    )
                    return@execute
                }
                if (!running) return@execute

                val port = resolvedService.port
                if (port <= 0 || port > 65535) {
                    recordFailure("服务端口异常：$port")
                    return@execute
                }

                mainHandler.post {
                    if (running && !serviceFound) {
                        serviceFound = true
                        mainHandler.removeCallbacks(refreshRunnable)
                        serviceName = resolvedService.serviceName
                        Log.d(TAG, "已发现服务，端口 $port")
                        observer.onChanged(port)
                    }
                }
            } catch (e: Exception) {
                recordFailure("服务验证异常：${e.javaClass.simpleName}: ${e.message}")
                Log.e(TAG, "服务验证失败", e)
            }
        }
    }

    /**
     * 判断地址是否属于本机。
     *
     * 除了逐个比对网卡地址，还额外认回环与 0.0.0.0：
     * 部分 ROM 的 mdnsd 会把本机服务解析成 127.0.0.1 或 0.0.0.0。
     */
    private fun isLocalAddress(addr: String): Boolean {
        if (addr == "127.0.0.1" || addr == "::1" || addr == "0.0.0.0" || addr == "::") return true
        return runCatching {
            NetworkInterface.getNetworkInterfaces()
                .asSequence()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.asSequence() }
                .any { it.hostAddress == addr }
        }.getOrDefault(false)
    }

    /** 记录失败原因，供界面展示 */
    @Volatile
    private var lastFailure: String? = null

    private fun recordFailure(reason: String) {
        lastFailure = reason
        Log.w(TAG, reason)
    }

    /** 取走并清空最近一条失败描述 */
    fun consumeFailure(): String? {
        val f = lastFailure
        lastFailure = null
        return f
    }


    internal class DiscoveryListener(private val adbMdns: AdbMdns) : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) {
            Log.d(TAG, "发现已开始: $serviceType")
            adbMdns.startFailedRetryCount = 0
            adbMdns.onDiscoveryStart()
        }

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            Log.e(TAG, "开始发现失败: $serviceType, errorCode=$errorCode")
            adbMdns.registered = false
            adbMdns.scheduleRetryStart()
        }

        override fun onDiscoveryStopped(serviceType: String) {
            Log.d(TAG, "发现已停止: $serviceType")
            adbMdns.onDiscoveryStop()
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            Log.e(TAG, "停止发现失败: $serviceType, errorCode=$errorCode")
            adbMdns.registered = false
            adbMdns.pendingRestart = false
            if (adbMdns.running) {
                adbMdns.mainHandler.postDelayed({
                    if (adbMdns.running && !adbMdns.registered) {
                        adbMdns.startDiscoveryInternal()
                    }
                }, RESTART_DELAY_MILLIS)
            }
        }

        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            Log.d(TAG, "发现服务: ${serviceInfo.serviceName}")
            adbMdns.onServiceFound(serviceInfo)
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
            Log.d(TAG, "服务丢失: ${serviceInfo.serviceName}")
            adbMdns.onServiceLost(serviceInfo)
        }
    }

    internal class ResolveListener(private val adbMdns: AdbMdns) : NsdManager.ResolveListener {
        override fun onResolveFailed(nsdServiceInfo: NsdServiceInfo, i: Int) {
            Log.e(TAG, "解析服务失败: ${nsdServiceInfo.serviceName}, errorCode=$i")
            adbMdns.resolving = false
        }

        override fun onServiceResolved(nsdServiceInfo: NsdServiceInfo) {
            Log.d(TAG, "解析服务成功: ${nsdServiceInfo.serviceName}, host=${nsdServiceInfo.host}, port=${nsdServiceInfo.port}")
            adbMdns.resolving = false
            adbMdns.onServiceResolved(nsdServiceInfo)
        }

    }

    companion object {
        const val TLS_CONNECT = "_adb-tls-connect._tcp"
        const val TLS_PAIRING = "_adb-tls-pairing._tcp"
        const val TAG = "AdbMdns"
        const val CHECK_INTERVAL_MILLIS = 500L
        const val INITIAL_DELAY_MILLIS = 2000L
        const val RESTART_DELAY_MILLIS = 100L
        const val RETRY_DELAY_MILLIS = 100L
        const val MAX_START_RETRY = 10
        const val MAX_REFRESH_COUNT = 100
    }
}