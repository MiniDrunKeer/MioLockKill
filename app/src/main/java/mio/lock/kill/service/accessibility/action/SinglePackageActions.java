package mio.lock.kill.service.accessibility.action;

import android.util.Log;

import mio.lock.kill.service.accessibility.config.TriggerConfigManager;
import mio.lock.kill.service.accessibility.shell.ShellExecutorRouter;

public class SinglePackageActions {

    private static final String TAG = "SinglePackageActions";

    private final ShellExecutorRouter router;

    public SinglePackageActions(ShellExecutorRouter router) {
        this.router = router;
    }

    public boolean execute(String pkg, String action) {
        if (pkg == null || pkg.isEmpty()) return false;

        String cmd;
        switch (action) {
            case TriggerConfigManager.ACTION_DISABLE:
                // ★ force-stop + pgrep（不加 -f，避免匹配到 sh 自己）+ kill -9
                cmd = "am force-stop " + pkg
                        + " ; "
                        + "pids=$(pgrep \"" + pkg + "\") ; "
                        + "if [ -n \"$pids\" ]; then kill -9 $pids 2>/dev/null; fi";
                Log.i(TAG, "停用(force-stop + pgrep kill): " + pkg);
                break;
            case TriggerConfigManager.ACTION_FREEZE:
                cmd = "pm disable-user --user 0 " + pkg;
                Log.i(TAG, "冻结(disable-user): " + pkg);
                break;
            case TriggerConfigManager.ACTION_SUSPEND:
                cmd = "pm suspend --user 0 " + pkg;
                Log.i(TAG, "挂起(suspend): " + pkg);
                break;
            case TriggerConfigManager.ACTION_DELETE:
                cmd = "pm uninstall " + pkg;
                Log.i(TAG, "删除(uninstall): " + pkg);
                break;
            default:
                Log.w(TAG, "未知动作: " + action);
                return false;
        }

        return router.execSuccess(cmd);
    }
}