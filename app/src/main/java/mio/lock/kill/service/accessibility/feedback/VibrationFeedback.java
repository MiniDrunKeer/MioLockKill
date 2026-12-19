package mio.lock.kill.service.accessibility.feedback;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;

/**
 * 震动反馈。
 *
 * 对应原 MyAccessibilityService 的 vibrate(boolean strong)。
 * 由 keyVibrateFeedback 开关控制是否真震。
 *
 * 轻震：30ms 单次
 * 强震：0-80-60-120 波形
 */
public class VibrationFeedback {

    private static final String TAG = "VibrationFeedback";

    private static final long VIBRATE_LIGHT_MS = 30;

    private final Context context;

    /** 外部注入的开关读取，避免直接依赖 SettingsPrefsManager */
    public interface SwitchProvider {
        boolean isVibrateEnabled();
    }

    private final SwitchProvider switchProvider;

    public VibrationFeedback(Context context, SwitchProvider switchProvider) {
        this.context = context.getApplicationContext();
        this.switchProvider = switchProvider;
    }

    /**
     * @param strong true = 触发时强震；false = 普通按键轻震
     */
    public void vibrate(boolean strong) {
        if (switchProvider == null || !switchProvider.isVibrateEnabled()) return;

        try {
            Vibrator vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator == null || !vibrator.hasVibrator()) return;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (strong) {
                    vibrator.vibrate(VibrationEffect.createWaveform(
                            new long[]{0, 80, 60, 120}, -1));
                } else {
                    vibrator.vibrate(VibrationEffect.createOneShot(
                            VIBRATE_LIGHT_MS, VibrationEffect.DEFAULT_AMPLITUDE));
                }
            } else {
                if (strong) {
                    vibrator.vibrate(new long[]{0, 80, 60, 120}, -1);
                } else {
                    vibrator.vibrate(VIBRATE_LIGHT_MS);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "震动失败: " + e.getMessage());
        }
    }
}