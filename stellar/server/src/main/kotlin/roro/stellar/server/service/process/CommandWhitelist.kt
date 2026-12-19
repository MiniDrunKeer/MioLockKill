// ===========================================================================
// 来源：游龙安全护盾（YouLong Security Shield）
//   https://github.com/iill392/youlong-security
//   应用包名：com.youlong.hd、com.youlong.tool
//   上游 Stellar 无此模块，系游龙 2026-10-31 新增的自研拦截/策略模块
//
// 本文件为游龙自研代码，按 AGPL-3.0 授权（Copyright (C) 2026 游龙）。
// 完整许可文本见本仓库 LICENSES/AGPL-3.0.txt。
//
// 修改说明（MioLockKill）：
//   - 移植自游龙安全护盾内嵌 Stellar 服务端的拦截/策略模块
//   - 对应游龙版本：9.9.x（该版本缺少后续新增的检测逻辑）
//   - MioLockKill 对原文件仅做包名适配（mio.lock.kill）与少量路径调整
//   - 本仓库未对本案做逐行重构，保留原实现
// ===========================================================================
package roro.stellar.server.service.process

import android.os.Bundle
import android.os.IBinder
import rikka.hidden.compat.ActivityManagerApis
import roro.stellar.server.ServerConstants
import roro.stellar.server.api.IContentProviderUtils
import roro.stellar.server.util.Logger
import java.util.concurrent.CopyOnWriteArraySet

object CommandWhitelist {
    private val LOGGER = Logger("CommandWhitelist")
    private const val CACHE_MS = 1000L
    private val cached = CopyOnWriteArraySet<String>()
    @Volatile private var lastRead = 0L

    fun contains(packageName: String?): Boolean {
        if (packageName.isNullOrEmpty()) return false
        val now = System.currentTimeMillis()
        if (now - lastRead > CACHE_MS) {
            fetchFromApp()
            lastRead = now
        }
        return cached.contains(packageName)
    }

    private fun fetchFromApp() {
        try {
            val authority = "${ServerConstants.MANAGER_APPLICATION_ID}.stellar"
            var provider: android.content.IContentProvider? = null
            val token: IBinder? = null
            try {
                provider = ActivityManagerApis.getContentProviderExternal(authority, 0, token, authority) ?: return
                val reply = IContentProviderUtils.callCompat(provider, null, authority, "getWhitelist", null, Bundle())
                if (reply != null) {
                    val list = reply.getStringArray("whitelist")
                    cached.clear()
                    if (list != null) cached.addAll(list)
                }
            } finally {
                if (provider != null) try { ActivityManagerApis.removeContentProviderExternal(authority, token) } catch (_: Throwable) {}
            }
        } catch (t: Throwable) {
            LOGGER.w(t, "从 App 获取白名单失败")
        }
    }
}
