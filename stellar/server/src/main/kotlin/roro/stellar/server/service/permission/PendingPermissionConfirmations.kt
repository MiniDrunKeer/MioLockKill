package roro.stellar.server.service.permission

internal object PendingPermissionConfirmations {

    private const val TTL_MS: Long = 5 * 60 * 1000L

    private data class Pending(
        val uid: Int,
        val pid: Int,
        val permission: String,
        val expireAt: Long
    )

    private val pendingMap = java.util.concurrent.ConcurrentHashMap<Int, Pending>()

    fun register(requestCode: Int, uid: Int, pid: Int, permission: String) {
        pendingMap[requestCode] = Pending(uid, pid, permission, System.currentTimeMillis() + TTL_MS)
    }

    fun consume(requestCode: Int, uid: Int, pid: Int, permission: String): Boolean {
        val item = pendingMap[requestCode] ?: return false

        if (System.currentTimeMillis() > item.expireAt) {
            pendingMap.remove(requestCode, item)
            return false
        }

        if (item.uid != uid || item.pid != pid || item.permission != permission) {
            return false
        }
        pendingMap.remove(requestCode, item)
        return true
    }
}