package mio.lock.kill.service.accessibility.config;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 触发配置读写。
 *
 * 读写 lock_killer_settings 里的这些 key：
 *   trigger_normal_modes / trigger_normal_count / trigger_normal_shake / trigger_normal_actions
 *   trigger_full_modes   / trigger_full_count   / trigger_full_shake   / trigger_full_actions
 *
 * 与 TriggerConfigStore.kt（UI 端）保持一致的 key，保证双向同步。
 */
public class TriggerConfigManager {

    private static final String TAG = "TriggerConfigManager";

    public static final String PREFS_SETTINGS = "lock_killer_settings";

    public static final String KEY_NORMAL_MODES = "trigger_normal_modes";
    public static final String KEY_NORMAL_COUNT = "trigger_normal_count";
    public static final String KEY_NORMAL_SHAKE = "trigger_normal_shake";
    public static final String KEY_NORMAL_ACTIONS = "trigger_normal_actions";
    public static final String KEY_FULL_MODES = "trigger_full_modes";
    public static final String KEY_FULL_COUNT = "trigger_full_count";
    public static final String KEY_FULL_SHAKE = "trigger_full_shake";
    public static final String KEY_FULL_ACTIONS = "trigger_full_actions";

    public static final String MODE_VOLUME_UP = "volume_up";
    public static final String MODE_VOLUME_DOWN = "volume_down";
    public static final String MODE_ANY_VOLUME = "any_volume";
    public static final String MODE_SHAKE = "shake";

    public static final String ACTION_DISABLE = "disable";
    public static final String ACTION_FREEZE = "freeze";
    public static final String ACTION_SUSPEND = "suspend";
    public static final String ACTION_DELETE = "delete";

    private TriggerConfig normal = defaultNormal();
    private TriggerConfig full = defaultFull();

    public TriggerConfig getNormal() { return normal; }
    public TriggerConfig getFull() { return full; }

    /** 重新从 SharedPreferences 读取 */
    public void load(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE);
        normal = readConfig(p, false);
        full = readConfig(p, true);

        Log.i(TAG, "触发配置：普通=" + normal);
        Log.i(TAG, "触发配置：全面=" + full);
    }

    // ============================================================
    // 内部
    // ============================================================

    private TriggerConfig readConfig(SharedPreferences p, boolean isFull) {
        String keyModes = isFull ? KEY_FULL_MODES : KEY_NORMAL_MODES;
        String keyCount = isFull ? KEY_FULL_COUNT : KEY_NORMAL_COUNT;
        String keyShake = isFull ? KEY_FULL_SHAKE : KEY_NORMAL_SHAKE;
        String keyActions = isFull ? KEY_FULL_ACTIONS : KEY_NORMAL_ACTIONS;

        String defaultMode = isFull ? MODE_ANY_VOLUME : MODE_VOLUME_UP;
        int defaultCount = isFull ? 5 : 3;

        Set<String> modeKeys = p.getStringSet(keyModes, null);
        Set<String> modes = (modeKeys == null || modeKeys.isEmpty())
                ? new HashSet<>(Collections.singletonList(defaultMode))
                : new HashSet<>(modeKeys);
        if (modes.isEmpty()) modes.add(defaultMode);

        int count = clampCount(p.getInt(keyCount, defaultCount));
        float shake = clampShake(p.getFloat(keyShake, 5f));

        Set<String> actionKeys = p.getStringSet(keyActions, null);
        List<String> actions = (actionKeys == null)
                ? new ArrayList<>(Collections.singletonList(ACTION_DISABLE))
                : new ArrayList<>(actionKeys);
        if (actions.isEmpty()) actions.add(ACTION_DISABLE);

        return new TriggerConfig(modes, count, shake, actions);
    }

    private static TriggerConfig defaultNormal() {
        return new TriggerConfig(
                new HashSet<>(Collections.singletonList(MODE_VOLUME_UP)),
                3, 5f,
                new ArrayList<>(Collections.singletonList(ACTION_DISABLE))
        );
    }

    private static TriggerConfig defaultFull() {
        return new TriggerConfig(
                new HashSet<>(Collections.singletonList(MODE_ANY_VOLUME)),
                5, 5f,
                new ArrayList<>(Collections.singletonList(ACTION_DISABLE))
        );
    }

    private static int clampCount(int v) {
        if (v < 1) return 1;
        if (v > 10) return 10;
        return v;
    }

    private static float clampShake(float v) {
        if (v < 1f) return 1f;
        if (v > 10f) return 10f;
        return v;
    }
}