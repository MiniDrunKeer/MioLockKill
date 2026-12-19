package mio.lock.kill.service.accessibility.config;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

import mio.lock.kill.ui.common.viewmodel.log.AppLogger;

/**
 * protection_prefs 读写。
 */
public class ProtectionPrefsManager {

    private static final String TAG = "ProtectionPrefs";

    public static final String PREFS = "protection_prefs";
    public static final String KEY_PROTECTION_ACTIVE = "protection_active";
    public static final String KEY_PROTECTED_PACKAGE = "protected_package";
    public static final String KEY_FULL_PROTECTION = "full_protection";
    public static final String KEY_BUILTIN_WHITELIST = "builtin_whitelist";
    public static final String KEY_USER_WHITELIST = "user_whitelist";

    private final SharedPreferences prefs;

    public ProtectionPrefsManager(Context ctx) {
        this.prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---- full_protection ----

    public boolean isFullProtection() {
        return prefs.getBoolean(KEY_FULL_PROTECTION, false);
    }

    public void setFullProtection(boolean enabled) {
        // ★ 堆栈日志：谁改的、改成什么
        AppLogger.INSTANCE.e(TAG, "===== setFullProtection(" + enabled + ") =====");
        AppLogger.INSTANCE.e(TAG, "调用栈:\n" + stackTraceToString());

        prefs.edit().putBoolean(KEY_FULL_PROTECTION, enabled).commit();
        AppLogger.INSTANCE.i(TAG, "setFullProtection: " + enabled);
    }

    private static String stackTraceToString() {
        StringBuilder sb = new StringBuilder();
        for (StackTraceElement e : Thread.currentThread().getStackTrace()) {
            sb.append("  at ").append(e.toString()).append("\n");
        }
        return sb.toString();
    }

    // ---- 白名单 ----

    public Set<String> getBuiltinWhitelist() {
        Set<String> s = prefs.getStringSet(KEY_BUILTIN_WHITELIST, null);
        return s != null ? new HashSet<>(s) : new HashSet<>();
    }

    public Set<String> getUserWhitelist() {
        Set<String> s = prefs.getStringSet(KEY_USER_WHITELIST, null);
        return s != null ? new HashSet<>(s) : new HashSet<>();
    }

    public void setUserWhitelist(Set<String> whitelist) {
        prefs.edit().putStringSet(KEY_USER_WHITELIST, new HashSet<>(whitelist)).commit();
    }
}