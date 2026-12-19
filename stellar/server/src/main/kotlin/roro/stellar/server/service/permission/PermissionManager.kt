package roro.stellar.server.service.permission

import android.os.Bundle
import rikka.hidden.compat.ActivityManagerApis
import rikka.hidden.compat.PackageManagerApis
import rikka.hidden.compat.PermissionManagerApis
import roro.stellar.StellarApiConstants
import roro.stellar.server.ClientManager
import roro.stellar.server.ConfigManager
import roro.stellar.server.ServerConstants
import roro.stellar.server.util.Logger
import roro.stellar.server.util.UserHandleCompat.getUserId

class PermissionManager(
    private val clientManager: ClientManager,
    private val configManager: ConfigManager
) {
    private val confirmation = PermissionConfirmation()
    private val checker = PermissionChecker(clientManager, configManager)
    private val requester = PermissionRequester(clientManager, configManager, confirmation)

    companion object {
        private val LOGGER = Logger("PermissionManager")
    }

    fun checkSelfPermission(uid: Int, pid: Int, permission: String): Boolean {
        // ★ manager 自己拉起服务，免授权
        if (isManagerUid(uid)) return true
        return checker.checkSelfPermission(uid, pid, permission)
    }

    /** uid 是否属于 manager 包 */
    private fun isManagerUid(uid: Int): Boolean {
        val managerPkg = ServerConstants.MANAGER_APPLICATION_ID
        if (managerPkg.isBlank()) return false
        return try {
            PackageManagerApis.getPackagesForUidNoThrow(uid)?.contains(managerPkg) == true
        } catch (_: Throwable) {
            false
        }
    }

    fun requestPermission(uid: Int, pid: Int, permission: String, requestCode: Int) {
        // ★ manager 已经免授权，不用再弹框
        if (isManagerUid(uid)) return
        requester.requestPermission(uid, pid, getUserId(uid), permission, requestCode)
    }

    fun shouldShowRequestPermissionRationale(uid: Int): Boolean =
        checker.shouldShowRequestPermissionRationale(uid)

    fun getSupportedPermissions(): Array<String> = StellarApiConstants.PERMISSIONS

    fun dispatchPermissionResult(
        requestUid: Int,
        requestPid: Int,
        requestCode: Int,
        data: Bundle
    ) = requester.dispatchPermissionResult(requestUid, requestPid, requestCode, data)

    fun consumePendingConfirmation(
        requestCode: Int,
        uid: Int,
        pid: Int,
        permission: String
    ): Boolean = requester.consumePendingConfirmation(requestCode, uid, pid, permission)

    fun getFlagForUid(uid: Int, permission: String): Int =
        configManager.getPermissionFlag(uid, permission)

    fun updateFlagForUid(uid: Int, permission: String, newFlag: Int) {
        for (record in clientManager.findClients(uid)) {
            val shouldStopApp = StellarApiConstants.isRuntimePermission(permission) &&
                    record.allowedMap[permission] == true &&
                    newFlag != ConfigManager.FLAG_GRANTED

            if (shouldStopApp) {
                ActivityManagerApis.forceStopPackageNoThrow(record.packageName, getUserId(uid))
            }

            record.allowedMap[permission] = newFlag == ConfigManager.FLAG_GRANTED
            record.onetimeMap[permission] = false
        }

        configManager.updatePermission(uid, permission, newFlag)
    }

    fun grantRuntimePermission(packageName: String, permissionName: String, userId: Int) {
        try {
            PermissionManagerApis.grantRuntimePermission(packageName, permissionName, userId)
        } catch (e: Exception) {
            throw RuntimeException("授予权限失败: ${e.message}", e)
        }
    }

    fun revokeRuntimePermission(packageName: String, permissionName: String, userId: Int) {
        try {
            PermissionManagerApis.revokeRuntimePermission(packageName, permissionName, userId)
        } catch (e: Exception) {
            throw RuntimeException("撤销权限失败: ${e.message}", e)
        }
    }
}