package mio.lock.kill

import android.app.Application
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.Module

/**
 * Koin 初始化。
 *
 * 之前这里加载的是 Dhizuku 自带的 `dataModule`（Room 数据库 + 权限仓库），
 * 那条依赖链只服务于「向第三方应用分发 Dhizuku API 权限」。
 * 本项目已移除 Dhizuku 权限接口，设备管理员功能完全依赖系统 DevicePolicyManager，
 * 因此不再需要任何注入模块，`modules` 保持为空列表。
 */
object KoinInitializer {
    fun init(application: Application) {
        startKoin {
            androidContext(application)
            modules(emptyList<Module>())
        }
    }
}
