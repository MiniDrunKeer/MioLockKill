package mio.lock.kill.ui.common.viewmodel.protect

/**
 * 持有 AutoProtectViewModel 的单例引用，
 * 让 MainActivity 在没有进入 AutoProtect Tab 时也能拿到 ViewModel 触发恢复逻辑。
 */
object AutoProtectViewModelHolder {

    @Volatile
    private var viewModel: AutoProtectViewModel? = null

    fun setViewModel(vm: AutoProtectViewModel) {
        viewModel = vm
    }

    fun getViewModel(): AutoProtectViewModel? = viewModel
}
