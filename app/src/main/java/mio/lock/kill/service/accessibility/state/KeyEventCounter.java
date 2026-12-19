package mio.lock.kill.service.accessibility.state;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * 音量键计数。
 *
 * 逻辑与原代码一致：
 * - 两次点击间隔 < CLICK_INTERVAL 时累加计数，否则重置为 1
 * - 计数达到目标时触发回调，并把计数清零
 * - RESET_DELAY 内没有新点击时，计数自动归零
 *
 * 三个通道独立计数：
 *   - 音量加
 *   - 音量减
 *   - 任意音量（按任意音量键都累加）
 */
public class KeyEventCounter {

    private static final String TAG = "KeyEventCounter";

    public static final long CLICK_INTERVAL = 600;
    public static final long RESET_DELAY = 800;
    public static final long FULL_PROTECT_RESET_DELAY = 1500;

    public interface TriggerCallback {
        void onTriggered();
    }

    private final Handler handler = new Handler(Looper.getMainLooper());

    private int upCount = 0;
    private int downCount = 0;
    private int anyCount = 0;

    private long lastUpTime = 0;
    private long lastDownTime = 0;
    private long lastAnyTime = 0;

    private final Runnable upReset = () -> upCount = 0;
    private final Runnable downReset = () -> downCount = 0;
    private final Runnable anyReset = () -> anyCount = 0;

    // ============================================================
    // 处理按键
    // ============================================================

    /**
     * 音量加。
     *
     * @param target   目标次数
     * @param onTick   每次未达标时的回调（用于轻震）
     * @param onTrigger 达标时的回调（用于强震 + 触发）
     * @return 当前计数
     */
    public int handleVolumeUp(int target, Runnable onTick, TriggerCallback onTrigger) {
        long now = System.currentTimeMillis();
        if (now - lastUpTime < CLICK_INTERVAL) upCount++;
        else upCount = 1;
        lastUpTime = now;

        handler.removeCallbacks(upReset);
        handler.postDelayed(upReset, RESET_DELAY);

        Log.d(TAG, "音量加计数: " + upCount + "/" + target);

        if (upCount >= target) {
            upCount = 0;
            if (onTrigger != null) onTrigger.onTriggered();
        } else {
            if (onTick != null) onTick.run();
        }
        return upCount;
    }

    public int handleVolumeDown(int target, Runnable onTick, TriggerCallback onTrigger) {
        long now = System.currentTimeMillis();
        if (now - lastDownTime < CLICK_INTERVAL) downCount++;
        else downCount = 1;
        lastDownTime = now;

        handler.removeCallbacks(downReset);
        handler.postDelayed(downReset, RESET_DELAY);

        Log.d(TAG, "音量减计数: " + downCount + "/" + target);

        if (downCount >= target) {
            downCount = 0;
            if (onTrigger != null) onTrigger.onTriggered();
        } else {
            if (onTick != null) onTick.run();
        }
        return downCount;
    }

    /**
     * 任意音量（音量加或减都算）。
     *
     * @param isFullProtection 决定用普通重置延迟还是全面重置延迟
     */
    public int handleAnyVolume(boolean isFullProtection, int target,
                               Runnable onTick, TriggerCallback onTrigger) {
        long now = System.currentTimeMillis();
        if (now - lastAnyTime < CLICK_INTERVAL) anyCount++;
        else anyCount = 1;
        lastAnyTime = now;

        handler.removeCallbacks(anyReset);
        handler.postDelayed(anyReset,
                isFullProtection ? FULL_PROTECT_RESET_DELAY : RESET_DELAY);

        Log.d(TAG, "任意音量计数: " + anyCount + "/" + target);

        if (anyCount >= target) {
            anyCount = 0;
            if (onTrigger != null) onTrigger.onTriggered();
        } else {
            if (onTick != null) onTick.run();
        }
        return anyCount;
    }

    // ============================================================
    // 重置
    // ============================================================

    public void reset() {
        upCount = 0;
        downCount = 0;
        anyCount = 0;
        lastUpTime = 0;
        lastDownTime = 0;
        lastAnyTime = 0;
        handler.removeCallbacks(upReset);
        handler.removeCallbacks(downReset);
        handler.removeCallbacks(anyReset);
    }
}