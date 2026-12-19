package mio.lock.kill.ui.common.viewmodel.protect

object ProtectViewModelHolder {

    @Volatile
    private var viewModel: ProtectViewModel? = null

    fun setViewModel(vm: ProtectViewModel) {
        viewModel = vm
    }

    fun getViewModel(): ProtectViewModel? = viewModel

    fun onFullProtectionResult(success: Boolean, count: Int) {
        viewModel?.onFullProtectionResult(success, count)
    }
}