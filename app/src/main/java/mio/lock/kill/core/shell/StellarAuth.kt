package mio.lock.kill.core.shell

import android.app.Application
import android.os.Parcel
import roro.stellar.Stellar
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * Stellar 服务身份校验。
 *
 * 不使用包名比较——那个方案在这个工程里永远失败
 * （管理器是 roro.stellar.manager，跟本 App 包名对不上）。
 *
 * 改成让服务端返回一个标识串，客户端比对。
 * 标识由本 App 在 ManagerProvider 里配置，
 * 只要对得上就说明连的是自己的服务。
 */
object StellarAuth {

    private const val TAG = "StellarAuth"

    /**
     * 服务端约定的标识。
     *
     * 与 ManagerProvider 中 METHOD_GET_SERVICE_TAG 返回的值保持一致。
     * 换字符串要两边一起改。
     */
    private const val SERVICE_TAG = "mio.lock.kill.stellar.v1"

    private var appContext: Application? = null

    /** 在 Application.onCreate() 里调用一次 */
    fun init(app: Application) {
        appContext = app
    }

    fun isBinderAlive(): Boolean = runCatching { Stellar.pingBinder() }.getOrDefault(false)

    /**
     * 是否是本 App 自己的 Stellar 服务。
     *
     * 判定依据：服务端返回的标识串等于 SERVICE_TAG。
     */
    fun isMyService(): Boolean {
        if (!isBinderAlive()) {
            AppLogger.d(TAG, "binder 不可用")
            return false
        }
        val tag = getServiceTag()
        val ok = tag == SERVICE_TAG
        AppLogger.d(TAG, "serviceTag=$tag match=$ok")
        return ok
    }

    /**
     * 向服务端索取标识串。
     *
     * 走 StellarProvider.call 的 METHOD_GET_SERVICE_TAG。
     * 老版本服务端没有这个方法时返回 null，判定为不匹配。
     */
    fun getServiceTag(): String? = runCatching {
        val ctx = appContext ?: return@runCatching null
        val uri = android.net.Uri.parse(
            "content://" + ctx.packageName + ".stellar"
        )
        val bundle = ctx.contentResolver.call(
            uri, METHOD_GET_SERVICE_TAG, null, null
        )
        bundle?.getString(KEY_SERVICE_TAG)
    }.getOrNull()

    /** 当前 Stellar 服务的管理包名（仅用于日志排查，不参与判定） */
    fun getServiceManagerPackage(): String? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            val code = 10002 // BINDER_TRANSACTION_getManagerPackage
            data.writeInterfaceToken("com.stellar.server.IStellarService")
            val binder = Stellar.binder ?: return null
            if (!binder.transact(code, data, reply, 0)) return null
            reply.readException()
            reply.readString()
        } catch (e: Exception) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    const val METHOD_GET_SERVICE_TAG = "getServiceTag"
    const val KEY_SERVICE_TAG = "serviceTag"
}
