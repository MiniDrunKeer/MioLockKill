package roro.stellar.server

import android.content.pm.PackageManager

object ServerConstants {
    const val MANAGER_APP_NOT_FOUND: Int = 50

    val MANAGER_APPLICATION_ID: String by lazy { resolveManagerPackageName() }

    private fun resolveManagerPackageName(): String {
        // 1. Dalvik 系统属性（部分环境 app_process -D 可能生效）
        System.getProperty("stellar.manager.package")?.let {
            if (it.isNotBlank()) return it
        }
        // 2. 环境变量（app_process 启动时继承，最可靠）
        System.getenv("STELLAR_MANAGER_PACKAGE")?.let {
            if (it.isNotBlank()) return it
        }
        // 3. 从 java.class.path 反查 APK
        try {
            val apk = System.getProperty("java.class.path")
                ?.substringBefore(":")
                ?.takeIf { it.endsWith(".apk") }
            if (apk != null) {
                val pm = android.app.ActivityThread.currentActivityThread()
                    ?.systemContext?.packageManager
                val pi = pm?.getPackageArchiveInfo(apk, 0)
                if (pi?.packageName != null) return pi.packageName
            }
        } catch (_: Throwable) {}
        // 4. 从 packageCodePath 反查
        try {
            val apk = android.app.ActivityThread.currentActivityThread()
                ?.systemContext?.packageCodePath
            if (apk != null) {
                val pm = android.app.ActivityThread.currentActivityThread()
                    ?.systemContext?.packageManager
                val pi = pm?.getPackageArchiveInfo(apk, 0)
                if (pi?.packageName != null) return pi.packageName
            }
        } catch (_: Throwable) {}
        // 5. 兜底
        return "roro.stellar.manager"
    }

    val REQUEST_PERMISSION_ACTION: String
        get() = "$MANAGER_APPLICATION_ID.intent.action.REQUEST_PERMISSION"

    val COMMAND_GUARD_ACTION: String
        get() = "$MANAGER_APPLICATION_ID.intent.action.COMMAND_GUARD"

    const val BINDER_TRANSACTION_getApplications: Int = 10001

    // ★ exit 事务码，供客户端 stopServer() 手动 transact
    const val BINDER_TRANSACTION_getManagerPackage: Int = 10002
    const val BINDER_TRANSACTION_exit: Int = 10003
}