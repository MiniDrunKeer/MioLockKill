package roro.stellar

import android.content.BroadcastReceiver
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import androidx.core.net.toUri
import com.stellar.api.BinderContainer
import roro.stellar.Stellar.onBinderReceived
import roro.stellar.Stellar.pingBinder

@Suppress("deprecation")
open class StellarProvider : ContentProvider() {

    override fun attachInfo(context: Context?, info: ProviderInfo) {
        super.attachInfo(context, info)
        check(!info.multiprocess) { "android:multiprocess must be false" }
        check(info.exported) { "android:exported must be true" }
        isProviderProcess = true
    }

    override fun onCreate(): Boolean = true

    private fun managerApplicationId(): String =
        context?.packageName ?: "roro.stellar.manager"

    private fun extraBinder(): String =
        "${managerApplicationId()}.intent.extra.BINDER"

    private fun extraClientBinder(): String =
        "${managerApplicationId()}.intent.extra.CLIENT_BINDER"

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (extras == null) return null
        extras.classLoader = BinderContainer::class.java.getClassLoader()

        val reply = Bundle()
        when (method) {
            METHOD_SEND_BINDER -> handleSendBinder(extras)
            METHOD_GET_BINDER -> if (!handleGetBinder(reply)) return null
            METHOD_SEND_USER_SERVICE -> return handleSendUserService(extras)
        }
        return reply
    }

    private fun handleSendBinder(extras: Bundle) {
        if (!isTrustedBinderSender()) {
            val badUid = android.os.Binder.getCallingUid()
            recordRejectedInjection(badUid)
            Log.e(TAG, "拒绝来自不可信来源的 Binder 注入：callingUid=$badUid")
            return
        }

        Log.i(TAG, "收到 Stellar Binder：current=${Stellar.binder}, alive=${pingBinder()}")

        if (pingBinder()) {
            if (isOwnServiceBinder(Stellar.binder)) {
                Log.w(TAG, "已有自家服务端 Binder，忽略重复发送")
                return
            }
            Log.w(TAG, "当前 Binder 非自家服务端（疑似外部注入），将用可信来源替换")
        }

        val container = extras.getParcelable<BinderContainer?>(extraBinder())
        if (container != null && container.binder != null) {
            Log.i(TAG, "接收并绑定 Stellar Binder")
            onBinderReceived(container.binder, context!!.packageName)

            if (enableMultiProcess) {
                val intent = Intent(ACTION_BINDER_RECEIVED)
                    .putExtra(extraBinder(), container)
                    .setPackage(context!!.packageName)
                context!!.sendBroadcast(intent)
            }
        } else {
            Log.e(TAG, "发送 Binder 的 extras 中没有有效 Binder")
        }
    }

    private fun handleGetBinder(reply: Bundle): Boolean {
        val binder: IBinder? = Stellar.binder
        if (binder == null || !binder.pingBinder()) return false
        reply.putParcelable(extraBinder(), BinderContainer(binder))
        return true
    }

    private fun handleSendUserService(extras: Bundle): Bundle? {
        val service = Stellar.getService() ?: run {
            Log.e(TAG, "Stellar 服务未连接，无法附加用户服务")
            return null
        }

        val container = extras.getParcelable<BinderContainer?>(extraBinder())
        if (container?.binder == null) {
            Log.e(TAG, "用户服务 extras 中没有有效 Binder")
            return null
        }

        try {
            service.attachUserService(container.binder, extras)
        } catch (e: Exception) {
            Log.e(TAG, "附加用户服务失败", e)
            return null
        }

        val reply = Bundle()
        Stellar.binder?.let { reply.putParcelable(extraBinder(), BinderContainer(it)) }
        Stellar.getClientBinder()?.let { reply.putParcelable(extraClientBinder(), BinderContainer(it)) }
        return reply
    }

    override fun query(uri: Uri, projection: Array<String?>?, selection: String?, selectionArgs: Array<String?>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String?>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String?>?): Int = 0

    private fun isOwnServiceBinder(binder: IBinder?): Boolean {
        if (binder == null) return false
        return try {
            if (!binder.pingBinder()) return false
            binder.interfaceDescriptor == "com.stellar.server.IStellarService"
        } catch (_: Throwable) { false }
    }

    private fun isTrustedBinderSender(): Boolean = try {
        val uid = android.os.Binder.getCallingUid()
        uid == 0 || uid == 1000 || uid == 2000
    } catch (_: Throwable) { false }

    companion object {
        private const val TAG = "StellarProvider"

        @JvmStatic
        val rejectedInjectionInfo: String get() = rejectedInfo

        private var rejectedCount = 0
        private var rejectedInfo = "无"

        private fun recordRejectedInjection(uid: Int) {
            rejectedCount++
            rejectedInfo = "已拒绝 $rejectedCount 次，最近一次来源 uid=$uid"
        }

        const val METHOD_SEND_BINDER: String = "sendBinder"
        const val METHOD_GET_BINDER: String = "getBinder"
        const val METHOD_SEND_USER_SERVICE: String = "sendUserService"
        const val ACTION_BINDER_RECEIVED: String = "com.stellar.api.action.BINDER_RECEIVED"

        private var enableMultiProcess = false
        private var isProviderProcess = false

        fun setIsProviderProcess(v: Boolean) { isProviderProcess = v }

        fun enableMultiProcessSupport(v: Boolean) {
            Log.d(TAG, if (v) "当前进程是 Provider 进程，启用多进程 Binder 转发" else "当前进程不是 Provider 进程，启用多进程 Binder 接收")
            isProviderProcess = v
            enableMultiProcess = true
        }

        @JvmStatic
        fun extraBinder(ctx: Context): String = "${ctx.packageName}.intent.extra.BINDER"

        @JvmStatic
        fun requestBinderForNonProviderProcess(context: Context) {
            if (isProviderProcess) return

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    val container = intent.getParcelableExtra<BinderContainer?>(extraBinder(ctx))
                    if (container?.binder != null) {
                        onBinderReceived(container.binder, ctx.packageName)
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, IntentFilter(ACTION_BINDER_RECEIVED), Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, IntentFilter(ACTION_BINDER_RECEIVED))
            }

            val reply = try {
                context.contentResolver.call(
                    ("content://" + context.packageName + ".stellar").toUri(),
                    METHOD_GET_BINDER, null, Bundle()
                )
            } catch (_: Throwable) { null }

            if (reply != null) {
                reply.classLoader = BinderContainer::class.java.getClassLoader()
                val container = reply.getParcelable<BinderContainer?>(extraBinder(context))
                if (container?.binder != null) {
                    onBinderReceived(container.binder, context.packageName)
                }
            }
        }
    }
}
