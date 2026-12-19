package mio.lock.kill.service.accessibility.action;

import java.util.List;

import mio.lock.kill.service.accessibility.shell.ShellExecutorRouter;

/**
 * 动作分发器。
 *
 * 单包 / 批量入口，供 MyAccessibilityService 调用。
 */
public class PackageActionExecutor {

    private final SinglePackageActions single;
    private final BatchPackageActions batch;

    public PackageActionExecutor(ShellExecutorRouter router) {
        this.single = new SinglePackageActions(router);
        this.batch = new BatchPackageActions(router);
    }

    /** 单包 */
    public boolean executeForPackage(String pkg, String action) {
        return single.execute(pkg, action);
    }

    /** 批量 */
    public boolean executeForAll(List<String> packages, String action) {
        return batch.execute(packages, action);
    }
}