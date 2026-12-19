package mio.lock.kill.ui.common.viewmodel.scan

import android.content.Context

/**
 * ScanViewModel 的全局 Holder。
 *
 * 按守则要求，没有 DI 框架，用 Holder 模式。
 * 实时扫描服务、安装卸载监听等也要拿到同一个 ViewModel 实例。
 */
object ScanViewModelHolder {

    @Volatile
    private var instance: ScanViewModel? = null

    fun init(context: Context): ScanViewModel {
        val existing = instance
        if (existing != null) return existing
        synchronized(this) {
            val again = instance
            if (again != null) return again
            val vm = ScanViewModel(context.applicationContext)
            instance = vm
            return vm
        }
    }

    fun get(): ScanViewModel? = instance

    fun clear() {
        synchronized(this) {
            instance = null
        }
    }
}