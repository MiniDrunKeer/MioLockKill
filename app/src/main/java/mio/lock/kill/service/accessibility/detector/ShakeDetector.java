package mio.lock.kill.service.accessibility.detector;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.util.Log;

/**
 * 摇晃检测。
 *
 * 用加速度计计算偏离重力的 delta，delta 超过阈值且不在冷却时间内 → 触发回调。
 *
 * 阈值与原代码一致：
 *   threshold = 2f + (targetStrength - 1f) * 8f
 *   即 strength=1 时 threshold=2，strength=10 时 threshold=74。
 *   targetStrength 由 TriggerConfig.shakeStrength 提供。
 *
 * 冷却 1500ms，避免连续触发。
 */
public class ShakeDetector implements SensorEventListener {

    private static final String TAG = "ShakeDetector";

    private static final long SHAKE_COOLDOWN = 1500;
    private static final float GRAVITY = SensorManager.GRAVITY_EARTH;

    public interface Callback {
        /** 是否应该响应摇晃（例如：防护是否开启、当前模式的 modes 是否包含 shake） */
        boolean shouldHandleShake();

        /** 当前模式的摇晃力度（1~10） */
        float getCurrentStrength();

        /** 触发 */
        void onShakeTriggered();
    }

    private final Context context;
    private final Callback callback;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private long lastShakeTime = 0;
    private boolean listening = false;

    public ShakeDetector(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
    }

    // ============================================================
    // 生命周期
    // ============================================================

    /** 初始化 SensorManager / 加速度计（幂等） */
    public void init() {
        try {
            if (sensorManager == null) {
                sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
            }
            if (sensorManager != null && accelerometer == null) {
                accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            }
            Log.i(TAG, "init: sensorManager=" + (sensorManager != null)
                    + " accelerometer=" + (accelerometer != null));
        } catch (Exception e) {
            Log.e(TAG, "init 异常", e);
        }
    }

    /**
     * 根据当前触发配置，判断是否需要监听摇晃。
     * 由 MyAccessibilityService 在配置变更 / 防护状态变更时调用。
     */
    public void updateListening(boolean needShake) {
        if (needShake && !listening) {
            start();
        } else if (!needShake && listening) {
            stop();
        }
    }

    public void start() {
        if (listening) return;
        if (sensorManager == null || accelerometer == null) {
            Log.w(TAG, "加速度计不可用，无法注册");
            return;
        }
        try {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
            listening = true;
            Log.i(TAG, "★ 加速度计注册成功");
        } catch (Exception e) {
            Log.e(TAG, "注册加速度计失败", e);
        }
    }

    public void stop() {
        if (!listening) return;
        if (sensorManager != null) {
            try {
                sensorManager.unregisterListener(this);
                Log.i(TAG, "★ 加速度计已注销");
            } catch (Exception ignored) {}
        }
        listening = false;
    }

    public void release() {
        stop();
        sensorManager = null;
        accelerometer = null;
    }

    // ============================================================
    // SensorEventListener
    // ============================================================

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;
        if (callback == null) return;
        if (!callback.shouldHandleShake()) return;

        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];
        float g = (float) Math.sqrt(x * x + y * y + z * z);
        float delta = Math.abs(g - GRAVITY);

        float targetStrength = callback.getCurrentStrength();
        float threshold = 2f + (targetStrength - 1f) * 8f;

        if (delta < threshold) return;

        long now = System.currentTimeMillis();
        if (now - lastShakeTime < SHAKE_COOLDOWN) return;
        lastShakeTime = now;

        Log.i(TAG, "★★★ 摇晃触发！delta=" + String.format("%.2f", delta)
                + " threshold=" + String.format("%.2f", threshold)
                + " strength=" + targetStrength);

        callback.onShakeTriggered();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // no-op
    }
}