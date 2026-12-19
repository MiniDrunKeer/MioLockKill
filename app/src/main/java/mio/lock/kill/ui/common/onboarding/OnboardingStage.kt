package mio.lock.kill.ui.common.onboarding

enum class OnboardingStage(val index: Int, val title: String) {
    Welcome(0, "欢迎"),
    Permission(1, "权限"),
    Whitelist(2, "白名单"),
    RivalApps(3, "清理");

    companion object {
        val TOTAL = entries.size
    }
}
