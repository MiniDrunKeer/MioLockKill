package roro.stellar.server

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import rikka.hidden.compat.ActivityManagerApis
import rikka.hidden.compat.PackageManagerApis
import rikka.hidden.compat.UserManagerApis
import roro.stellar.StellarApiConstants.PERMISSIONS
import roro.stellar.StellarApiConstants.PERMISSION_KEY
import roro.stellar.StellarApiConstants.PERMISSION_STELLAR
import roro.stellar.server.StellarConfig.PackageEntry
import roro.stellar.server.api.IContentProviderUtils
import roro.stellar.server.ktx.workerHandler
import roro.stellar.server.shizuku.ShizukuApiConstants
import roro.stellar.server.util.Logger
import roro.stellar.server.util.PackageManagerCompat
import roro.stellar.server.util.ProviderDiscovery
import roro.stellar.server.util.UserHandleCompat

class ConfigManager {

    private val mWriteRunner: Runnable = Runnable { saveToManager(config) }

    private val config: StellarConfig
    private val configLoadedFromManager: Boolean
    val packages: MutableMap<Int, PackageEntry>
        get() = LinkedHashMap(config.packages)

    init {
        val loadResult = loadFromManagerWithStatus()
        this.config = loadResult.first
        this.configLoadedFromManager = loadResult.second

        var changed = false

        // 清理 uid 已消失 / 包已变的条目
        for (entry in LinkedHashMap(config.packages)) {
            val packages = PackageManagerApis.getPackagesForUidNoThrow(entry.key)
            if (packages.isEmpty()) {
                config.packages.remove(entry.key)
                changed = true
                continue
            }
            var needRemoving = true
            for (packageName in entry.value.packages) {
                if (packages.contains(packageName)) {
                    needRemoving = false
                    break
                }
            }
            if (needRemoving) {
                config.packages.remove(entry.key)
                changed = true
            }
        }

        // 扫描已声明 Stellar / Shizuku 的应用
        for (userId in UserManagerApis.getUserIdsNoThrow()) {
            for (pi in PackageManagerCompat.getInstalledPackagesNoThrow(
                (PackageManager.MATCH_ALL or PackageManager.GET_META_DATA or PackageManager.GET_PROVIDERS).toLong(),
                userId
            )) {
                if (pi?.applicationInfo == null) continue
                if (pi.packageName == ServerConstants.MANAGER_APPLICATION_ID) continue
                val declared = pi.applicationInfo!!.metaData
                    ?.getString(PERMISSION_KEY, "")
                    ?.split(",")?.map { it.trim() }
                    ?.any { PERMISSIONS.contains(it) } == true
                if (!declared && !ProviderDiscovery.hasStellarProvider(pi)) continue

                val uid = pi.applicationInfo!!.uid
                updateLocked(uid, arrayListOf(pi.packageName))
                changed = true
            }
        }

        if (changed && configLoadedFromManager) scheduleWriteLocked()
    }

    private fun scheduleWriteLocked() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (workerHandler.hasCallbacks(mWriteRunner)) return
        } else {
            workerHandler.removeCallbacks(mWriteRunner)
        }
        workerHandler.postDelayed(mWriteRunner, WRITE_DELAY)
    }

    private fun findLocked(uid: Int): PackageEntry? = config.packages[uid]

    fun find(uid: Int): PackageEntry? = synchronized(this) { findLocked(uid) }

    // ======================================================================
    // ★ 自定义权限：shell_allow / risk_intercept
    //   直接读写管理器侧 SharedPreferences（通过 ContentProvider），
    //   不走 config.packages 内存，因此重启服务端不会丢。
    // ======================================================================

    fun getPermissionFlag(uid: Int, permission: String): Int {
        if (permission in CUSTOM_PERMISSIONS) {
            return getCustomFlagFromManager(uid, permission)
        }
        synchronized(this) {
            return findLocked(uid)?.permissions?.get(permission) ?: FLAG_ASK
        }
    }

    fun updatePermission(uid: Int, permission: String, newFlag: Int) {
        if (permission in CUSTOM_PERMISSIONS) {
            setCustomFlagToManager(uid, permission, newFlag)
            return
        }
        synchronized(this) { updatePermissionLocked(uid, permission, newFlag) }
    }

    private fun getCustomFlagFromManager(uid: Int, permission: String): Int {
        return try {
            val extras = Bundle().apply {
                putInt("uid", uid)
                putString("permission", permission)
            }
            val reply = callProvider("getCustomFlag", extras) ?: return FLAG_ASK
            reply.getInt("flag", FLAG_ASK)
        } catch (t: Throwable) {
            LOGGER.w(t, "getCustomFlagFromManager failed: uid=%d, permission=%s", uid, permission)
            FLAG_ASK
        }
    }

    private fun setCustomFlagToManager(uid: Int, permission: String, flag: Int) {
        try {
            val extras = Bundle().apply {
                putInt("uid", uid)
                putString("permission", permission)
                putInt("flag", flag)
            }
            callProvider("setCustomFlag", extras)
            LOGGER.i("setCustomFlagToManager: uid=%d, permission=%s, flag=%d", uid, permission, flag)
        } catch (t: Throwable) {
            LOGGER.w(t, "setCustomFlagToManager failed: uid=%d, permission=%s", uid, permission)
        }
    }

    fun findOldConfigByPackageName(currentUid: Int, packageName: String): Pair<Int, PackageEntry>? {
        synchronized(this) {
            for ((uid, entry) in config.packages) {
                if (uid == currentUid) continue
                if (entry.packages.contains(packageName)) return Pair(uid, entry)
            }
            return null
        }
    }

    fun createConfigWithAllPermissions(uid: Int, packageName: String) {
        synchronized(this) {
            val userId = UserHandleCompat.getUserId(uid)
            val ai = PackageManagerCompat.getApplicationInfo(packageName, PackageManager.GET_META_DATA.toLong(), userId)
            if (ai == null) {
                updateLocked(uid, mutableListOf(packageName))
                return
            }
            val declaredPermissions = LinkedHashSet<String>()
            for (p in (ai.metaData?.getString(PERMISSION_KEY, "") ?: "").split(",").map { it.trim() }) {
                if (PERMISSIONS.contains(p)) declaredPermissions.add(p)
            }
            val entry = PackageEntry()
            entry.packages.add(packageName)
            for (p in declaredPermissions) entry.permissions[p] = FLAG_ASK
            if (entry.permissions.isEmpty()) entry.permissions[PERMISSION_STELLAR] = FLAG_ASK
            config.packages[uid] = entry
            scheduleWriteLocked()
        }
    }

    private fun updateLocked(uid: Int, packages: MutableList<String>?) {
        var entry = findLocked(uid)
        if (entry == null) {
            entry = PackageEntry()
            entry.permissions[PERMISSION_STELLAR] = FLAG_ASK
            config.packages[uid] = entry
        }
        packages?.forEach { if (!entry.packages.contains(it)) entry.packages.add(it) }
        scheduleWriteLocked()
    }

    fun update(uid: Int, packages: MutableList<String>?) = synchronized(this) { updateLocked(uid, packages) }

    private fun updatePermissionLocked(uid: Int, permission: String, newFlag: Int) {
        var entry = findLocked(uid)
        if (entry == null) {
            entry = PackageEntry()
            entry.packages.addAll(PackageManagerApis.getPackagesForUidNoThrow(uid))
            config.packages[uid] = entry
        } else if (entry.packages.isEmpty()) {
            entry.packages.addAll(PackageManagerApis.getPackagesForUidNoThrow(uid))
        }
        entry.permissions[permission] = newFlag
        scheduleWriteLocked()
    }

    fun remove(uid: Int) = synchronized(this) { config.packages.remove(uid); scheduleWriteLocked() }

    fun isShizukuCompatEnabled(): Boolean = synchronized(this) { config.shizukuCompatEnabled }
    fun setShizukuCompatEnabled(enabled: Boolean) {
        synchronized(this) {
            if (config.shizukuCompatEnabled != enabled) {
                config.shizukuCompatEnabled = enabled
                scheduleWriteLocked()
            }
        }
    }

    fun isAccessibilityAutoStartEnabled(): Boolean = false
    fun isDaemonEnabled(): Boolean = synchronized(this) { config.daemonEnabled }
    fun setDaemonEnabled(enabled: Boolean) {
        synchronized(this) {
            if (config.daemonEnabled != enabled) {
                config.daemonEnabled = enabled
                scheduleWriteLocked()
            }
        }
    }

    companion object {
        private val LOGGER: Logger = Logger("ConfigManager")

        const val FLAG_ASK: Int = 0
        const val FLAG_GRANTED: Int = 1
        const val FLAG_DENIED: Int = 2

        /**
         * ★ 自定义权限：不走内存 config，直接读写管理器 SharedPreferences。
         * 这样服务端重启、手机重启都不会丢。
         */
        private val CUSTOM_PERMISSIONS = setOf("shell_allow", "risk_intercept")

        private val GSON_IN: Gson = GsonBuilder().create()
        private val GSON_OUT: Gson = GsonBuilder().setVersion(StellarConfig.LATEST_VERSION.toDouble()).create()

        private const val WRITE_DELAY = 1000L
        private val MANAGER_PROVIDER: String get() = "${ServerConstants.MANAGER_APPLICATION_ID}.stellar"

        private fun callProvider(method: String, extras: Bundle?): Bundle? {
            val token: IBinder? = null
            var provider: android.content.IContentProvider? = null
            return try {
                provider = ActivityManagerApis.getContentProviderExternal(MANAGER_PROVIDER, 0, token, MANAGER_PROVIDER) ?: return null
                IContentProviderUtils.callCompat(provider, null, MANAGER_PROVIDER, method, null, extras ?: Bundle())
            } catch (tr: Throwable) {
                LOGGER.e(tr, "ContentProvider 调用失败: %s", method)
                null
            } finally {
                if (provider != null) try { ActivityManagerApis.removeContentProviderExternal(MANAGER_PROVIDER, token) } catch (_: Throwable) {}
            }
        }

        fun loadFromManagerWithStatus(): Pair<StellarConfig, Boolean> {
            return try {
                val reply = callProvider("loadConfig", null) ?: return Pair(StellarConfig(), false)
                val json = reply.getString("configJson")
                Pair(if (json != null) GSON_IN.fromJson(json, StellarConfig::class.java) ?: StellarConfig() else StellarConfig(), true)
            } catch (tr: Throwable) {
                LOGGER.w(tr, "从 manager 加载配置失败")
                Pair(StellarConfig(), false)
            }
        }

        fun saveToManager(config: StellarConfig) {
            try {
                val json = GSON_OUT.toJson(config)
                callProvider("saveConfig", Bundle().apply { putString("configJson", json) })
            } catch (tr: Throwable) {
                LOGGER.e(tr, "保存配置到 manager 失败")
            }
        }
    }
}
