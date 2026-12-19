package mio.lock.kill;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

public class SoundKeyListener {
    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean isListening = false;
    private String protectedPackage = "";
    private int retryCount = 0;
    private static final int MAX_RETRY = 20;
    private boolean isFullProtection = false;

    public SoundKeyListener(Activity activity) {
        this.activity = activity;
        loadProtectionMode();
    }

    public void startListening(String packageName) {
        this.protectedPackage = packageName;
        this.isListening = true;
        this.retryCount = 0;

        if (packageName == null || packageName.isEmpty()) {
            this.isFullProtection = true;
        }

        saveProtectionState(true, packageName);

        tryStartProtection();
    }

    public void startFullProtection() {
        this.protectedPackage = "";
        this.isListening = true;
        this.isFullProtection = true;
        this.retryCount = 0;

        saveProtectionState(true, "");

        tryStartProtection();
    }

    private void tryStartProtection() {
        MyAccessibilityService service = MyAccessibilityService.getInstance();
        if (service != null) {
            service.setFullProtection(this.isFullProtection);
            service.startProtection(isFullProtection ? "" : protectedPackage);
            return;
        }

        if (retryCount < MAX_RETRY) {
            retryCount++;
            handler.postDelayed(this::tryStartProtection, 500);
        }
    }

    public void stopListening() {
        this.isListening = false;
        // ★ 不再重置 isFullProtection，保留用户设置的持久化值
        // this.isFullProtection = false;
        this.protectedPackage = "";
        this.retryCount = MAX_RETRY;
        handler.removeCallbacksAndMessages(null);

        clearProtectionState();

        MyAccessibilityService service = MyAccessibilityService.getInstance();
        if (service != null) {
            service.setFullProtection(false);
            service.stopProtection();
        }
    }

    public void setFullProtection(boolean enabled) {
        this.isFullProtection = enabled;

        SharedPreferences prefs = activity.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE);
        prefs.edit().putBoolean("full_protection", enabled).apply();
    }

    public boolean isFullProtection() {
        return isFullProtection;
    }

    public void toggleProtectionMode() {
        setFullProtection(!isFullProtection);
    }

    public boolean isListening() {
        return isListening;
    }

    public String getProtectedPackage() {
        return protectedPackage;
    }

    private void saveProtectionState(boolean active, String packageName) {
        SharedPreferences prefs = activity.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean("protection_active", active)
                .putString("protected_package", packageName)
                .putBoolean("full_protection", isFullProtection)
                .apply();
    }

    private void clearProtectionState() {
        SharedPreferences prefs = activity.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean("protection_active", false)
                .putString("protected_package", "")
                // ★ 不再清 full_protection，保留用户设置
                // .putBoolean("full_protection", false)
                .apply();
    }

    private void loadProtectionMode() {
        SharedPreferences prefs = activity.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE);
        this.isFullProtection = prefs.getBoolean("full_protection", false);
    }

    public void restoreProtectionState() {
        SharedPreferences prefs = activity.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE);
        boolean wasActive = prefs.getBoolean("protection_active", false);
        String savedPackage = prefs.getString("protected_package", "");
        boolean wasFullProtection = prefs.getBoolean("full_protection", false);

        if (wasActive) {
            if (wasFullProtection) {
                startFullProtection();
            } else if (!savedPackage.isEmpty()) {
                startListening(savedPackage);
            }
        }
    }

    public void addToWhitelist(String packageName) {
        MyAccessibilityService service = MyAccessibilityService.getInstance();
        if (service != null) {
            service.addToWhitelist(packageName);
        }
    }

    public void removeFromWhitelist(String packageName) {
        MyAccessibilityService service = MyAccessibilityService.getInstance();
        if (service != null) {
            service.removeFromWhitelist(packageName);
        }
    }
}