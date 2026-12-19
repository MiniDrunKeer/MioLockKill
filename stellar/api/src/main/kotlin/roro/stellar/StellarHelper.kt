package roro.stellar

import android.content.Context
import roro.stellar.Stellar.pingBinder
import roro.stellar.Stellar.sELinuxContext
import roro.stellar.Stellar.uid
import roro.stellar.Stellar.version

object StellarHelper {
    private const val SHIZUKU_PACKAGE_NAME = "moe.shizuku.privileged.api"

    private val managerPackageName: String?
        get() = Stellar.getPackageName()

    fun isManagerInstalled(context: Context): Boolean {
        val pkg = managerPackageName ?: return false
        return try {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            try {
                context.packageManager.getPackageInfo(SHIZUKU_PACKAGE_NAME, 0)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun openManager(context: Context): Boolean {
        val pkg = managerPackageName ?: return false
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            intent?.let {
                context.startActivity(it)
                true
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    val serviceInfo: ServiceInfo?
        get() = if (!pingBinder()) null else try {
            ServiceInfo(uid, version, sELinuxContext)
        } catch (_: Exception) {
            null
        }

    class ServiceInfo(
        val uid: Int,
        val version: Int,
        val seLinuxContext: String?
    ) {
        val isRoot: Boolean
            get() = uid == 0

        val isAdb: Boolean
            get() = uid == 2000

        override fun toString(): String =
            "ServiceInfo{uid=$uid, version=$version, seLinuxContext='$seLinuxContext'}"
    }
}
