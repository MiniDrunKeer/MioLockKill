package roro.stellar.server.binder

import android.content.IContentProvider
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcelable
import com.stellar.api.BinderContainer
import rikka.hidden.compat.ActivityManagerApis
import rikka.hidden.compat.DeviceIdleControllerApis
import roro.stellar.server.ServerConstants
import roro.stellar.server.api.IContentProviderUtils
import roro.stellar.server.shizuku.ShizukuApiConstants
import roro.stellar.server.shizuku.ShizukuServiceIntercept
import roro.stellar.server.util.Logger

object BinderDistributor {
    private val LOGGER = Logger("BinderDistributor")

    private val MANAGER_EXTRA_BINDER: String
        get() = "${ServerConstants.MANAGER_APPLICATION_ID}.intent.extra.BINDER"

    private val UPSTREAM_EXTRA_BINDER: String
        get() = "roro.stellar.manager.intent.extra.BINDER"

    fun sendBinderToManager(binder: Binder?) = sendBinderToManager(binder, 0)

    fun sendBinderToManager(binder: Binder?, userId: Int) {
        sendBinderInternal(
            packageName = ServerConstants.MANAGER_APPLICATION_ID,
            userId = userId,
            providerSuffix = ".stellar",
            extraKeys = arrayOf(MANAGER_EXTRA_BINDER),
            binderContainer = BinderContainer(binder),
            logPrefix = "",
            retry = true,
            onRetry = { sendBinderToManager(binder, userId, retry = false) }
        )
    }

    private fun sendBinderToManager(binder: Binder?, userId: Int, retry: Boolean): Boolean {
        return sendBinderInternal(
            packageName = ServerConstants.MANAGER_APPLICATION_ID,
            userId = userId,
            providerSuffix = ".stellar",
            extraKeys = arrayOf(MANAGER_EXTRA_BINDER),
            binderContainer = BinderContainer(binder),
            logPrefix = "",
            retry = retry,
            onRetry = { sendBinderToManager(binder, userId, retry = false) }
        )
    }

    fun sendBinderToUserApp(
        binder: Binder?,
        packageName: String?,
        userId: Int,
        retry: Boolean = true
    ): Boolean {
        if (packageName == null) return false
        return sendBinderInternal(
            packageName = packageName,
            userId = userId,
            providerSuffix = ".stellar",
            extraKeys = arrayOf(
                UPSTREAM_EXTRA_BINDER,
                "$packageName.intent.extra.BINDER",
                MANAGER_EXTRA_BINDER
            ),
            binderContainer = BinderContainer(binder),
            logPrefix = "",
            retry = retry,
            onRetry = { sendBinderToUserApp(binder, packageName, userId, false) }
        )
    }

    fun sendShizukuBinderToUserApp(
        shizukuIntercept: ShizukuServiceIntercept?,
        packageName: String?,
        userId: Int,
        retry: Boolean = true
    ): Boolean {
        if (shizukuIntercept == null || packageName == null) return false
        return sendBinderInternal(
            packageName = packageName,
            userId = userId,
            providerSuffix = ".shizuku",
            extraKeys = arrayOf(ShizukuApiConstants.EXTRA_BINDER),
            binderContainer = moe.shizuku.api.BinderContainer(shizukuIntercept.asBinder()),
            logPrefix = "Shizuku ",
            retry = retry,
            onRetry = { sendShizukuBinderToUserApp(shizukuIntercept, packageName, userId, false) }
        )
    }

    private fun sendBinderInternal(
        packageName: String?,
        userId: Int,
        providerSuffix: String,
        extraKeys: Array<String>,
        binderContainer: Parcelable,
        logPrefix: String,
        retry: Boolean,
        onRetry: (() -> Unit)?
    ): Boolean {
        if (packageName == null) return false
        try {
            DeviceIdleControllerApis.addPowerSaveTempWhitelistApp(packageName, 30_000L, userId, 316, "shell")
        } catch (_: Throwable) {}

        val name = "$packageName$providerSuffix"
        var provider: IContentProvider? = null
        val token: IBinder? = null

        try {
            provider = ActivityManagerApis.getContentProviderExternal(name, userId, token, name) ?: return false
            if (!provider.asBinder().pingBinder()) {
                if (retry && onRetry != null) {
                    Thread.sleep(300)
                    onRetry()
                }
                return false
            }
            val extra = Bundle()
            extraKeys.forEach { key -> extra.putParcelable(key, binderContainer) }
            val reply = IContentProviderUtils.callCompat(provider, null, name, "sendBinder", null, extra)
            if (reply != null) return true
            if (retry && onRetry != null) {
                Thread.sleep(300)
                onRetry()
            }
            return false
        } catch (tr: Throwable) {
            return false
        } finally {
            if (provider != null) {
                try {
                    ActivityManagerApis.removeContentProviderExternal(name, token)
                } catch (_: Throwable) {}
            }
        }
    }
}