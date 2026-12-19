package mio.lock.kill.ui.common.viewmodel.appmanage

enum class AppFilter(val label: String) {
    ALL("全部"),
    FROZEN("已冻结"),
    NOT_FROZEN("未冻结"),
    SUSPENDED("已挂起"),
    NOT_SUSPENDED("未挂起");
}
