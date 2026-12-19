package dev.stellar.hijack

import android.content.Context
import android.content.pm.PackageInfo
import android.net.Uri
import android.os.Parcel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.parcelablelist.ParcelableListSlice
import roro.stellar.Stellar
import roro.stellar.server.ServerConstants
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HomeViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState = _uiState.asStateFlow()

    fun log(line: String) {
        val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        _uiState.update { it.copy(logs = it.logs + "[$time] $line") }
    }

    fun clearLogs() = _uiState.update { it.copy(logs = emptyList()) }

    fun refreshStatus(context: Context) {
        log("========== refreshStatus 开始 ==========")

        // ── 1. Binder 探活 ──
        val alive = runCatching { Stellar.pingBinder() }.getOrDefault(false)
        val uid = runCatching { Stellar.uid }.getOrDefault(-1)
        log("[1] binder=$alive, uid=$uid, pkg=${context.packageName}")

        // ── 2. authority 构造与诊断 ──
        val authority = "${context.packageName}.stellar"
        val authorityHex = authority.toByteArray(Charsets.UTF_8)
            .joinToString("") { "%02x".format(it) }
        log("[2] authority 原文='$authority'")
        log("[2] authority 长度=${authority.length}")
        log("[2] authority hex=$authorityHex")

        // ── 3. Uri 解析诊断 ──
        val uri = Uri.parse("content://$authority")
        log("[3] Uri.toString=${uri}")
        log("[3] scheme=${uri.scheme}, authority=${uri.authority}, path=${uri.path}")
        log("[3] authority 是否为空=${uri.authority == null}")

        // ── 4. Provider 探活 ──
        var providerOk = false
        var providerErr: String? = null
        if (!alive) {
            providerErr = "binder 不通，跳过 Provider 探活"
        } else if (uri.authority == null) {
            providerErr = "Uri.authority 为 null（构造非法），跳过 call"
        } else {
            try {
                log("[4] 即将调用 contentResolver.call(uri, ${ManagerProvider.METHOD_GET_SHIZUKU_COMPAT}, null, null)")
                val start = System.currentTimeMillis()
                val res = context.contentResolver.call(
                    uri,
                    ManagerProvider.METHOD_GET_SHIZUKU_COMPAT,
                    null,
                    null
                )
                val cost = System.currentTimeMillis() - start
                providerOk = res != null
                if (res == null) {
                    providerErr = "call 返回 null（authority 存在但 Provider 未响应，耗时 ${cost}ms）"
                } else {
                    log("[4] call 成功 耗时=${cost}ms, keys=${res.keySet()}")
                    res.keySet().forEach { k ->
                        log("[4]   $k = ${res.get(k)}")
                    }
                }
            } catch (e: SecurityException) {
                providerErr = "SecurityException: ${e.message}"
            } catch (e: Throwable) {
                val sw = java.io.StringWriter()
                e.printStackTrace(java.io.PrintWriter(sw))
                providerErr = "${e::class.java.simpleName}: ${e.message}"
                log("[4] 堆栈:\n${sw.toString().take(2000)}")
            }
        }

        // ── 5. 汇总 ──
        log("[5] 汇总: binder=$alive, provider=$providerOk, uid=$uid")
        if (providerErr != null) log("[5] Provider 失败原因: $providerErr")

        val isRunning = alive && providerOk
        val scope = if (isRunning) {
            when (uid) {
                0 -> "Root"
                2000 -> "ADB"
                else -> "UID $uid"
            }
        } else "未连接"

        log("[5] 结论: isRunning=$isRunning, scope=$scope")
        _uiState.update { it.copy(isRunning = isRunning, scopeText = scope) }

        if (isRunning) {
            log("[5] 触发 loadApps")
            loadApps(context)
        } else {
            log("[5] 不加载应用列表")
        }
        log("========== refreshStatus 结束 ==========")
    }

    fun loadApps(context: Context) {
        val ping = runCatching { Stellar.pingBinder() }.getOrDefault(false)
        log("[loadApps] 进入, pingBinder=$ping")
        if (!ping) {
            log("[loadApps] pingBinder=false，直接返回")
            return
        }
        _uiState.update { it.copy(isLoadingApps = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                val binder = Stellar.binder
                log("[loadApps] binder=${binder != null}")
                if (binder == null) {
                    log("[loadApps] binder 为 null，返回")
                    return@launch
                }
                data.writeInterfaceToken("com.stellar.server.IStellarService")
                data.writeInt(-1)
                log("[loadApps] transact 开始, code=${ServerConstants.BINDER_TRANSACTION_getApplications}")
                val start = System.currentTimeMillis()
                binder.transact(ServerConstants.BINDER_TRANSACTION_getApplications, data, reply, 0)
                log("[loadApps] transact 完成 耗时=${System.currentTimeMillis() - start}ms")
                reply.readException()
                @Suppress("UNCHECKED_CAST")
                val packages = (ParcelableListSlice.CREATOR.createFromParcel(reply)
                    as ParcelableListSlice<PackageInfo>).list ?: emptyList()
                log("[loadApps] 拿到包数量=${packages.size}")

                val pm = context.packageManager
                val list = packages.mapNotNull { pi ->
                    val ai = pi.applicationInfo ?: return@mapNotNull null
                    val label = runCatching { pm.getApplicationLabel(ai).toString() }
                        .getOrDefault(pi.packageName)
                    val isShizuku = isShizukuClient(pi) || hasShizukuProvider(pi)
                    val permission = if (isShizuku) "shizuku" else "stellar"
                    val rawFlag = runCatching { Stellar.getFlagForUid(ai.uid, permission) }
                        .getOrDefault(0)
                    val uiFlag = if (isShizuku) shizukuToUiFlag(rawFlag) else rawFlag
                    AppItem(pi, label, isShizuku, uiFlag)
                }.sortedWith(
                    compareByDescending<AppItem> { it.state == 1 }.thenBy { it.label }
                )
                log("[loadApps] 映射完成, 条目=${list.size}")

                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(apps = list, isLoadingApps = false) }
                }
            } catch (e: Exception) {
                log("[loadApps] 异常 ${e::class.java.simpleName}: ${e.message}")
                val sw = java.io.StringWriter()
                e.printStackTrace(java.io.PrintWriter(sw))
                log("[loadApps] 堆栈:\n${sw.toString().take(2000)}")
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(isLoadingApps = false) }
                }
            } finally {
                runCatching { reply.recycle() }
                runCatching { data.recycle() }
                log("[loadApps] 退出")
            }
        }
    }

    fun updateAppFlag(app: AppItem, uiFlag: Int) {
        log("[updateFlag] pkg=${app.info.packageName}, uiFlag=$uiFlag")
        _uiState.update { state ->
            state.copy(apps = state.apps.map {
                if (it.info.packageName == app.info.packageName) it.copy(state = uiFlag) else it
            })
        }
        viewModelScope.launch(Dispatchers.IO) {
            val permission = if (app.isShizuku) "shizuku" else "stellar"
            val actual = if (app.isShizuku) uiToShizukuFlag(uiFlag) else uiFlag
            runCatching {
                Stellar.updateFlagForUid(app.info.applicationInfo!!.uid, permission, actual)
            }.onFailure {
                log("[updateFlag] 失败: ${it::class.java.simpleName}: ${it.message}")
            }.onSuccess {
                log("[updateFlag] 成功 uid=${app.info.applicationInfo!!.uid}, actual=$actual")
            }
        }
    }

    private fun isShizukuClient(pi: PackageInfo): Boolean {
        val meta = pi.applicationInfo?.metaData ?: return false
        return meta.getBoolean("moe.shizuku.client.V3_SUPPORT", false) ||
                meta.getString("moe.shizuku.client.V3_SUPPORT") == "true"
    }

    private fun hasShizukuProvider(pi: PackageInfo): Boolean {
        val expected = "${pi.packageName}.shizuku"
        return pi.providers?.any { p ->
            p.authority?.split(";")?.any { it.trim() == expected } == true
        } == true
    }

    private fun shizukuToUiFlag(shizuku: Int): Int =
        when (shizuku) { 2 -> 1; 4 -> 2; else -> 0 }

    private fun uiToShizukuFlag(ui: Int): Int =
        when (ui) { 1 -> 2; 2 -> 4; else -> 0 }
}