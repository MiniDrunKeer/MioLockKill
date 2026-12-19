package mio.lock.kill.service.accessibility.state;

/**
 * 运行时防护状态。
 *
 * 对应原 MyAccessibilityService 里的：
 *   isProtectionActive / isFullProtection / protectedPackage
 *
 * 全部用 volatile，因为可能被主线程 + 无障碍线程 + 后台线程访问。
 */
public class ProtectionState {

    /** 是否正在防护 */
    public volatile boolean isProtectionActive = false;

    /** 是否全面防护 */
    public volatile boolean isFullProtection = false;

    /** 当前保护的应用包名（全面模式时为空） */
    public volatile String protectedPackage = "";

    /** 当前前台应用包名 */
    public volatile String currentForegroundPackage = "";

    // ---- 便捷方法 ----

    public void reset() {
        isProtectionActive = false;
        isFullProtection = false;
        protectedPackage = "";
    }

    public void startProtection(String pkg, boolean full) {
        this.protectedPackage = (pkg != null) ? pkg : "";
        this.isProtectionActive = true;
        this.isFullProtection = full;
    }

    public void stopProtection() {
        this.isProtectionActive = false;
        this.protectedPackage = "";
        this.isFullProtection = false;
    }
}