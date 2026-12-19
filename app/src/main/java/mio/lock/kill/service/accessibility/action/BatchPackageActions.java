package mio.lock.kill.service.accessibility.action;

import android.util.Log;

import java.util.ArrayList;
import java.util.List;

import mio.lock.kill.service.accessibility.config.TriggerConfigManager;
import mio.lock.kill.service.accessibility.shell.ShellExecutorRouter;

/**
 * 批量动作执行器（并发优化版）。
 *
 * 策略：
 * - 按 CPU 核数动态决定并发度
 * - 不同动作使用不同并发上限：
 *   - am force-stop  → cores × 2, 上限 16
 *   - pm disable-user→ cores × 1, 上限 8
 *   - pm suspend     → cores × 1, 上限 8
 *   - pm uninstall   → cores × 1, 上限 4
 * - 分片执行：每 N 个一批，批内并行、批间串行
 * - 单条失败不影响其他，整体返回“是否至少一条成功”
 */
public class BatchPackageActions {

    private static final String TAG = "BatchPackageActions";

    /** 整体超时兜底（毫秒），防止极端情况卡死 */
    private static final long OVERALL_TIMEOUT_MS = 60_000L;

    private final ShellExecutorRouter router;

    public BatchPackageActions(ShellExecutorRouter router) {
        this.router = router;
    }

    /**
     * 对一批包名执行同一个动作。
     *
     * @return 是否至少有一个命令成功（用于上层判断是否展示特效）
     */
    public boolean execute(List<String> packages, String action) {
        if (packages == null || packages.isEmpty()) return false;

        // ---- 1. 根据动作决定命令前缀和并发度 ----
        String cmdPrefix;
        int concurrency;
        switch (action) {
            case TriggerConfigManager.ACTION_DISABLE:
                cmdPrefix = "am force-stop ";
                concurrency = calcConcurrency(2, 16);   // 快速动作，可高并发
                break;
            case TriggerConfigManager.ACTION_FREEZE:
                cmdPrefix = "pm disable-user --user 0 ";
                concurrency = calcConcurrency(1, 8);
                break;
            case TriggerConfigManager.ACTION_SUSPEND:
                cmdPrefix = "pm suspend --user 0 ";
                concurrency = calcConcurrency(1, 8);
                break;
            case TriggerConfigManager.ACTION_DELETE:
                cmdPrefix = "pm uninstall ";
                concurrency = calcConcurrency(1, 4);    // uninstall 上限 4，避免 PMS 锁竞争
                break;
            default:
                Log.w(TAG, "未知批量动作: " + action);
                return false;
        }

        // ---- 2. 过滤 + 去重 ----
        List<String> validPkgs = new ArrayList<>();
        for (String p : packages) {
            if (p != null && !p.isEmpty() && !validPkgs.contains(p)) {
                validPkgs.add(p);
            }
        }
        if (validPkgs.isEmpty()) return false;

        Log.i(TAG, "批量执行: action=" + action
                + ", 总数=" + validPkgs.size()
                + ", 并发=" + concurrency
                + ", CPU核数=" + Runtime.getRuntime().availableProcessors());

        // ---- 3. 分片并发执行 ----
        long start = System.currentTimeMillis();
        boolean anySuccess = executeChunked(validPkgs, cmdPrefix, concurrency);
        long cost = System.currentTimeMillis() - start;

        Log.i(TAG, "批量执行完成: 耗时=" + cost + "ms, anySuccess=" + anySuccess);

        // ---- 4. 超时兜底日志（仅记录，不强制中断） ----
        if (cost > OVERALL_TIMEOUT_MS) {
            Log.w(TAG, "批量执行超过 " + OVERALL_TIMEOUT_MS + "ms，实际 " + cost + "ms");
        }

        return anySuccess;
    }

    // ============================================================
    // 分片并发执行
    // ============================================================

    /**
     * 每 concurrency 个一批，批内并行、批间串行。
     * 单批命令：`(cmd1) & (cmd2) & ... & (cmdN) & wait`
     */
    private boolean executeChunked(List<String> pkgs, String cmdPrefix, int concurrency) {
        boolean anySuccess = false;

        for (int i = 0; i < pkgs.size(); i += concurrency) {
            int end = Math.min(i + concurrency, pkgs.size());
            List<String> chunk = pkgs.subList(i, end);

            String batchCmd = buildBatchCmd(chunk, cmdPrefix);
            boolean ok = router.execSuccess(batchCmd);

            Log.d(TAG, "  分片 " + (i / concurrency + 1)
                    + " 完成, 数量=" + chunk.size()
                    + ", 成功=" + ok);

            if (ok) anySuccess = true;
        }

        return anySuccess;
    }

    /**
     * 拼一批并发命令：`(cmd1) & (cmd2) & ... & wait`
     */
    private String buildBatchCmd(List<String> pkgs, String cmdPrefix) {
        StringBuilder sb = new StringBuilder();
        for (String p : pkgs) {
            // 每条命令用子 shell 包裹，`&` 后台执行，最后 `wait` 等全部
            sb.append("(").append(cmdPrefix).append(p).append(") >/dev/null 2>&1 & ");
        }
        sb.append("wait");
        return sb.toString();
    }

    // ============================================================
    // 并发度计算
    // ============================================================

    /**
     * 按 CPU 核数动态计算并发度。
     *
     * @param factor CPU 核数倍数（1=核数，2=核数×2）
     * @param maxCap 硬上限（防过度并发）
     * @return [2, maxCap] 范围内的并发度
     */
    private int calcConcurrency(int factor, int maxCap) {
        int cores = Runtime.getRuntime().availableProcessors();
        int value = cores * factor;
        // 下限 2，上限 maxCap
        return Math.max(2, Math.min(maxCap, value));
    }
}