package mio.lock.kill.service.accessibility.detector;

import android.accessibilityservice.AccessibilityService;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;

import mio.lock.kill.service.accessibility.whitelist.WhitelistManager;

/**
 * 悬浮窗检测。
 *
 * 遍历系统窗口，找出：
 * - TYPE_ACCESSIBILITY_OVERLAY 类型（无障碍弹窗）
 * - TYPE_APPLICATION 且全屏（>= 95% 宽、>= 90% 高）且拥有悬浮窗权限
 *
 * 命中后通过 Callback 通知上层，由上层决定怎么处理。
 *
 * 冷却 10 秒，同一个包名不重复上报。
 */
public class OverlayDetector {

    private static final String TAG = "OverlayDetector";

    private static final String PREFS_AUTO_PROTECT = "auto_protect_prefs";
    private static final String KEY_DETECT_OVERLAY = "detect_overlay";
    private static final String KEY_DETECT_A11Y_OVERLAY = "detect_a11y_overlay";

    private static final long OVERLAY_COOLDOWN = 10000;

    public interface Callback {
        void onSuspect(String packageName, String reason);
    }

    private final WhitelistManager whitelist;
    private final Callback callback;

    private String lastSuspect = "";
    private long lastSuspectTime = 0;

    public OverlayDetector(WhitelistManager whitelist, Callback callback) {
        this.whitelist = whitelist;
        this.callback = callback;
    }

    // ============================================================
    // 入口
    // ============================================================

    public void check(AccessibilityService service) {
        if (service == null) return;
        try {
            SharedPreferences prefs = service.getSharedPreferences(PREFS_AUTO_PROTECT, Context.MODE_PRIVATE);
            boolean overlayEnabled = prefs.getBoolean(KEY_DETECT_OVERLAY, true);
            boolean a11yOverlayEnabled = prefs.getBoolean(KEY_DETECT_A11Y_OVERLAY, true);
            if (!overlayEnabled && !a11yOverlayEnabled) return;

            List<AccessibilityWindowInfo> windows = service.getWindows();
            if (windows == null || windows.isEmpty()) return;

            DisplayMetrics dm = service.getResources().getDisplayMetrics();
            int screenWidth = dm.widthPixels;
            int screenHeight = dm.heightPixels;

            String suspect = null;
            String suspectReason = null;

            for (AccessibilityWindowInfo window : windows) {
                int windowType = window.getType();

                if (windowType != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
                        && windowType != AccessibilityWindowInfo.TYPE_APPLICATION) {
                    continue;
                }

                String pkg = getWindowPackage(window);
                if (pkg == null || pkg.equals(service.getPackageName())) continue;
                if (whitelist.contains(pkg) || isWhitelistedFromPrefs(service, pkg)) continue;
                if (isSystemApp(service, pkg)) continue;

                if (windowType == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY && a11yOverlayEnabled) {
                    suspect = pkg;
                    suspectReason = "无障碍弹窗";
                    break;
                }

                if (windowType == AccessibilityWindowInfo.TYPE_APPLICATION && overlayEnabled) {
                    if (!hasOverlayPermission(service, pkg)) continue;

                    Rect bounds = new Rect();
                    window.getBoundsInScreen(bounds);
                    int w = bounds.width();
                    int h = bounds.height();

                    boolean fullWidth = w >= screenWidth * 0.95;
                    boolean fullHeight = h >= screenHeight * 0.9;

                    if (fullWidth && fullHeight) {
                        suspect = pkg;
                        suspectReason = "全屏悬浮窗";
                        break;
                    }
                }
            }

            if (suspect == null) {
                lastSuspect = "";
                return;
            }

            long now = System.currentTimeMillis();
            if (suspect.equals(lastSuspect) && (now - lastSuspectTime) < OVERLAY_COOLDOWN) {
                return;
            }
            lastSuspect = suspect;
            lastSuspectTime = now;

            Log.w(TAG, "★ 悬浮窗可疑应用: " + suspect + " (" + suspectReason + ")");
            if (callback != null) callback.onSuspect(suspect, suspectReason);

        } catch (Exception e) {
            Log.e(TAG, "悬浮窗检测异常", e);
        }
    }

    // ============================================================
    // 内部工具
    // ============================================================

    private String getWindowPackage(AccessibilityWindowInfo window) {
        try {
            AccessibilityNodeInfo root = window.getRoot();
            if (root != null && root.getPackageName() != null) {
                return root.getPackageName().toString();
            }
        } catch (Exception ignored) {}
        return null;
    }

    private boolean hasOverlayPermission(Context ctx, String pkg) {
        try {
            AppOpsManager appOps = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            int mode = appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    ctx.getPackageManager().getPackageUid(pkg, 0),
                    pkg
            );
            return mode == AppOpsManager.MODE_ALLOWED
                    || mode == AppOpsManager.MODE_FOREGROUND;
        } catch (Exception e) {
            return false;
        }
    }

    /** 兜底：直接读 protection_prefs 里的白名单（原代码逻辑，防止内存白名单未同步） */
    private boolean isWhitelistedFromPrefs(Context ctx, String pkg) {
        try {
            SharedPreferences prefs = ctx.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE);
            java.util.Set<String> builtin = prefs.getStringSet("builtin_whitelist", new java.util.HashSet<>());
            java.util.Set<String> user = prefs.getStringSet("user_whitelist", new java.util.HashSet<>());
            return (builtin != null && builtin.contains(pkg))
                    || (user != null && user.contains(pkg));
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isSystemApp(Context ctx, String pkg) {
        try {
            ApplicationInfo info = ctx.getPackageManager().getApplicationInfo(pkg, 0);
            int flags = info.flags;
            return (flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    || (flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
        } catch (Exception e) {
            return true;
        }
    }
}