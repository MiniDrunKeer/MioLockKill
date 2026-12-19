package mio.lock.kill.service.accessibility.config;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * lock_killer_settings 读写。
 *
 * 负责的 key：
 *   - block_volume           阻止音量调节
 *   - show_block_effect      显示拦截特效
 *   - key_vibrate_feedback   按键震动反馈
 *   - redirect_after_block   拦截后跳转
 */
public class SettingsPrefsManager {

    private static final String TAG = "SettingsPrefs";

    public static final String PREFS = "lock_killer_settings";
    public static final String KEY_BLOCK_VOLUME = "block_volume";
    public static final String KEY_SHOW_BLOCK_EFFECT = "show_block_effect";
    public static final String KEY_KEY_VIBRATE_FEEDBACK = "key_vibrate_feedback";
    public static final String KEY_REDIRECT_AFTER_BLOCK = "redirect_after_block";

    private final SharedPreferences prefs;

    public SettingsPrefsManager(Context ctx) {
        this.prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---- block_volume ----

    public boolean isBlockVolume() {
        return prefs.getBoolean(KEY_BLOCK_VOLUME, true);
    }

    public void setBlockVolume(boolean enabled) {
        prefs.edit().putBoolean(KEY_BLOCK_VOLUME, enabled).apply();
        Log.i(TAG, "setBlockVolume: " + enabled);
    }

    // ---- show_block_effect ----

    public boolean isShowBlockEffect() {
        return prefs.getBoolean(KEY_SHOW_BLOCK_EFFECT, true);
    }

    public void setShowBlockEffect(boolean enabled) {
        prefs.edit().putBoolean(KEY_SHOW_BLOCK_EFFECT, enabled).apply();
        Log.i(TAG, "setShowBlockEffect: " + enabled);
    }

    // ---- key_vibrate_feedback ----

    public boolean isKeyVibrateFeedback() {
        return prefs.getBoolean(KEY_KEY_VIBRATE_FEEDBACK, false);
    }

    public void setKeyVibrateFeedback(boolean enabled) {
        prefs.edit().putBoolean(KEY_KEY_VIBRATE_FEEDBACK, enabled).apply();
        Log.i(TAG, "setKeyVibrateFeedback: " + enabled);
    }

    // ---- redirect_after_block ----

    public boolean isRedirectAfterBlock() {
        return prefs.getBoolean(KEY_REDIRECT_AFTER_BLOCK, true);
    }
}