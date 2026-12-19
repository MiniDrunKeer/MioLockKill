package mio.lock.kill.service.accessibility.shell;

import android.util.Log;

/**
 * 命令执行器路由。
 *
 * 优先级：Shizuku > Root > Runtime（与原代码一致）。
 * 上层只需要调 exec()，不用关心底层是哪个通道。
 */
public class ShellExecutorRouter {

    private static final String TAG = "ShellExecutorRouter";

    private final ShizukuExecutor shizuku = new ShizukuExecutor();
    private final RootExecutor root = new RootExecutor();
    private final RuntimeExecutor runtime = new RuntimeExecutor();

    /**
     * 选一个当前可用的通道。
     * 优先 Shizuku，其次 Root，最后 Runtime（无权限 fallback）。
     */
    public ShellExecutor pick() {
        if (shizuku.isAvailable()) return shizuku;
        if (root.isAvailable()) return root;
        return runtime;
    }

    /**
     * 直接执行命令，返回 stdout / "ERROR: ..." / null。
     */
    public String exec(String command) {
        ShellExecutor e = pick();
        String result = e.exec(command);
        Log.d(TAG, "exec via " + e.getClass().getSimpleName() + ": " + command
                + " -> " + (result == null ? "null" : result.substring(0, Math.min(80, result.length()))));
        return result;
    }

    /**
     * 判断某条命令是否成功执行（用于上层判断 pm uninstall 是否真的成功）。
     *
     * 规则：
     * - 结果非空，且不以 "ERROR: " 开头 → 成功
     * - 否则失败
     */
    public boolean execSuccess(String command) {
        String r = exec(command);
        if (r == null) return false;
        return !r.startsWith("ERROR:");
    }

    /** Shizuku 通道（供上层查询是否 Shizuku 模式） */
    public ShizukuExecutor getShizuku() { return shizuku; }

    /** Root 通道（供上层查询是否 Root 模式） */
    public RootExecutor getRoot() { return root; }
}