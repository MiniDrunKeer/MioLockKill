package mio.lock.kill;

import mio.lock.kill.core.autodetect.AutoDetectService;
import mio.lock.kill.core.protect.ProtectOverlay;
import mio.lock.kill.core.protect.RescueFloatBall;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import mio.lock.kill.service.accessibility.action.PackageActionExecutor;
import mio.lock.kill.service.accessibility.config.ProtectionPrefsManager;
import mio.lock.kill.service.accessibility.config.SettingsPrefsManager;
import mio.lock.kill.service.accessibility.config.TriggerConfig;
import mio.lock.kill.service.accessibility.config.TriggerConfigManager;
import mio.lock.kill.service.accessibility.detector.OverlayDetector;
import mio.lock.kill.service.accessibility.detector.ShakeDetector;
import mio.lock.kill.service.accessibility.feedback.SoundFeedbackPlayer;
import mio.lock.kill.service.accessibility.feedback.VibrationFeedback;
import mio.lock.kill.service.accessibility.shell.ShellExecutorRouter;
import mio.lock.kill.service.accessibility.state.KeyEventCounter;
import mio.lock.kill.service.accessibility.state.ProtectionState;
import mio.lock.kill.service.accessibility.whitelist.WhitelistManager;

/**
 * 无障碍服务主入口。
 */
public class MyAccessibilityService extends AccessibilityService {

    private static final String TAG = "MyAccessibilityService";

    private static MyAccessibilityService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());

    // ============================================================
    // 去重锁
    // ============================================================
    private static final String LOCK_FILE_NAME = "mio_trigger.lock";
    private static final long TRIGGER_COOLDOWN_MS = 800L;

    private static volatile long sLastTriggerTime = 0L;

    // ★ 伪安全模式去重字段
    private long lastKillTime = 0L;
    private String lastKilledPkg = "";

    // ============================================================
    // 各个 manager / 子模块
    // ============================================================

    private ShellExecutorRouter shellRouter;
    private TriggerConfigManager triggerConfigManager;
    private SettingsPrefsManager settingsPrefs;
    private ProtectionPrefsManager protectionPrefs;
    private WhitelistManager whitelistManager;
    private ProtectionState protectionState;
    private KeyEventCounter keyEventCounter;
    private ShakeDetector shakeDetector;
    private OverlayDetector overlayDetector;
    private SoundFeedbackPlayer soundPlayer;
    private VibrationFeedback vibrationFeedback;
    private PackageActionExecutor actionExecutor;

    // ============================================================
    // 病毒警告红框
    // ============================================================

    private android.view.View virusAlertView = null;
    private android.view.WindowManager virusAlertWm = null;
    private android.os.CountDownTimer virusActionTimer = null;

    // ============================================================
    // 生命周期
    // ============================================================

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        Log.i(TAG, "★ onCreate 被调用");

        initManagers();
        soundPlayer.init();
        shakeDetector.init();
    }

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;

        AccessibilityServiceInfo info = new AccessibilityServiceInfo();
        info.eventTypes = AccessibilityEvent.TYPES_ALL_MASK;
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
        info.notificationTimeout = 100;
        info.flags = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS |
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS |
                AccessibilityServiceInfo.DEFAULT;
        setServiceInfo(info);

        Log.i(TAG, "★ onServiceConnected, flags=" + info.flags);

        reloadAllConfigs();
        startGuardIfNeeded();

        // ProtectOverlay 需要无障碍句柄才能用 TYPE_ACCESSIBILITY_OVERLAY 盖屏
        ProtectOverlay.INSTANCE.attach(this);
        // 悬浮球同样依赖无障碍句柄（TYPE_ACCESSIBILITY_OVERLAY）
        // 覆盖守卫：窗口一变动就判断，命中立即压制
        mio.lock.kill.core.protect.OverlayGuard.INSTANCE.attach(this);
        RescueFloatBall.INSTANCE.attach(this);

        // autoRestore 同样会跑一串同步 Shell 命令，必须离开主线程
        new Thread(() -> {
            try {
                mio.lock.kill.core.protect.ProtectCenter.INSTANCE.autoRestore(
                        MyAccessibilityService.this);
            } catch (Throwable t) {
                Log.w(TAG, "autoRestore failed: " + t.getMessage());
            }
        }, "guard-autorestore").start();
    }
    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.i(TAG, "onDestroy: ★ 服务被销毁");
        dismissVirusAlert();
        mio.lock.kill.core.protect.OverlayGuard.INSTANCE.detach();
        RescueFloatBall.INSTANCE.detach();
        ProtectOverlay.INSTANCE.detach();
        instance = null;

        protectionState.isProtectionActive = false;
        soundPlayer.release();
        shakeDetector.release();
    }

    @Override
    public void onInterrupt() {
        // no-op
    }

    // ============================================================
    // 初始化
    // ============================================================

    private void initManagers() {
        shellRouter = new ShellExecutorRouter();
        triggerConfigManager = new TriggerConfigManager();
        settingsPrefs = new SettingsPrefsManager(this);
        protectionPrefs = new ProtectionPrefsManager(this);
        whitelistManager = new WhitelistManager(this);
        protectionState = new ProtectionState();
        keyEventCounter = new KeyEventCounter();

        shakeDetector = new ShakeDetector(this, shakeCallback);
        overlayDetector = new OverlayDetector(whitelistManager, overlayCallback);

        soundPlayer = new SoundFeedbackPlayer(this);
        vibrationFeedback = new VibrationFeedback(this, () -> settingsPrefs.isKeyVibrateFeedback());

        actionExecutor = new PackageActionExecutor(shellRouter);

        reloadAllConfigs();
    }

    private void reloadAllConfigs() {
        whitelistManager.load();
        triggerConfigManager.load(this);

        protectionState.isFullProtection = protectionPrefs.isFullProtection();
        protectionState.currentForegroundPackage = "";

        updateShakeListening();
    }

    // ============================================================
    // ShakeDetector 回调
    // ============================================================

    private final ShakeDetector.Callback shakeCallback = new ShakeDetector.Callback() {
        @Override
        public boolean shouldHandleShake() {
            if (!protectionState.isProtectionActive) {
                Log.w(TAG, "★ 摇晃触发但防护未开启，忽略");
                return false;
            }
            TriggerConfig cfg = currentConfig();
            return cfg.hasMode(TriggerConfigManager.MODE_SHAKE);
        }

        @Override
        public float getCurrentStrength() {
            return currentConfig().shakeStrength;
        }

        @Override
        public void onShakeTriggered() {
            if (protectionState.isFullProtection) {
                soundPlayer.playFullMode();
                executeFullProtection();
            } else {
                soundPlayer.playNormalMode();
                executeNormalActions();
            }
        }
    };

    // ============================================================
    // OverlayDetector 回调
    // ============================================================

    private final OverlayDetector.Callback overlayCallback = new OverlayDetector.Callback() {
        @Override
        public void onSuspect(String packageName, String reason) {
            AutoDetectService.onOverlayDetected(MyAccessibilityService.this, packageName, reason);
        }
    };

    // ============================================================
    // 无障碍事件
    // ============================================================

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        int type = event.getEventType();

        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (event.getPackageName() != null) {
                String pkg = event.getPackageName().toString();
                protectionState.currentForegroundPackage = pkg;

                checkFakeSafeModeKill(pkg);
            }
            overlayDetector.check(this);
        } else if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            // 窗口层级变动 → 立即判断是否被覆盖并压制
            mio.lock.kill.core.protect.OverlayGuard.INSTANCE.onWindowsChanged();
            overlayDetector.check(this);
        }
    }

    // ============================================================
    // 伪安全模式：前台 App 打开时立即击杀
    // ============================================================

    private void checkFakeSafeModeKill(String pkg) {
        try {
            if (!mio.lock.kill.core.safemode.FakeSafeModeManager.INSTANCE.isEnabled(this)) {
                return;
            }

            if (whitelistManager.contains(pkg)) return;
            if (pkg.equals(getPackageName())) return;

            try {
                android.content.pm.ApplicationInfo ai =
                        getPackageManager().getApplicationInfo(pkg, 0);
                if ((ai.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) return;
            } catch (Exception e) {
                return;
            }

            long now = System.currentTimeMillis();
            if (pkg.equals(lastKilledPkg) && now - lastKillTime < 500) return;
            lastKilledPkg = pkg;
            lastKillTime = now;

            Log.i(TAG, "🛡️ [安全模式] 检测到前台 App: " + pkg + "，立即击杀");
            killAppAsync(pkg);

        } catch (Exception e) {
            Log.e(TAG, "checkFakeSafeModeKill 异常: " + e.getMessage());
        }
    }

    private void killAppAsync(String pkg) {
        new Thread(() -> {
            try {
                mio.lock.kill.core.safemode.FakeSafeModeKiller.INSTANCE.killApp(this, pkg);
            } catch (Exception e) {
                Log.e(TAG, "killAppAsync 异常: " + e.getMessage());
            }
        }).start();
    }

    // ============================================================
    // 按键事件（★ 通道 A：无障碍监听）
    // ============================================================

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        int action = event.getAction();

        if (action != KeyEvent.ACTION_DOWN) return super.onKeyEvent(event);
        if (!protectionState.isProtectionActive) return super.onKeyEvent(event);

        TriggerConfig cfg = currentConfig();
        Set<String> modes = cfg.modes;
        boolean blockVolume = settingsPrefs.isBlockVolume();

        boolean matched = false;
        if (modes.contains(TriggerConfigManager.MODE_ANY_VOLUME)) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                matched = true;
            }
        }
        if (!matched && modes.contains(TriggerConfigManager.MODE_VOLUME_UP)
                && keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            matched = true;
        }
        if (!matched && modes.contains(TriggerConfigManager.MODE_VOLUME_DOWN)
                && keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            matched = true;
        }

        if (!matched) return super.onKeyEvent(event);

        Log.d(TAG, "无障碍: 命中音量键 key=" + keyCode);
        keyEventCounter.handleAnyVolume(
                protectionState.isFullProtection,
                cfg.clickCount,
                () -> vibrationFeedback.vibrate(false),
                () -> {
                    Log.i(TAG, "★★★ 无障碍触发 ★★★");
                    if (checkAndSetTriggerLock()) {
                        vibrationFeedback.vibrate(true);
                        triggerByVolume("accessibility");
                    } else {
                        Log.i(TAG, "★ 去重：sh 刚触发过，跳过");
                    }
                }
        );

        return blockVolume;
    }

    // ============================================================
    // 摇晃监听管理
    // ============================================================

    private void updateShakeListening() {
        TriggerConfig cfg = currentConfig();
        boolean needShake = cfg.hasMode(TriggerConfigManager.MODE_SHAKE);
        shakeDetector.updateListening(needShake);
    }

    // ============================================================
    // 触发执行
    // ============================================================

    private void triggerByVolume(String source) {
        Log.i(TAG, "★★★ 按键触发: " + source + " full=" + protectionState.isFullProtection);
        if (protectionState.isFullProtection) {
            soundPlayer.playFullMode();
            executeFullProtection();
        } else {
            soundPlayer.playNormalMode();
            executeNormalActions();
        }
    }

    // ============================================================
    // 去重锁
    // ============================================================

    private File getLockFile() {
        return new File(mio.lock.kill.core.keepalive.DaemonPaths.INSTANCE.triggerLock(this));
    }

    private boolean checkAndSetTriggerLock() {
        long now = System.currentTimeMillis();

        if (now - sLastTriggerTime < TRIGGER_COOLDOWN_MS) {
            Log.d(TAG, "内存锁：距上次 " + (now - sLastTriggerTime) + "ms，跳过");
            return false;
        }

        try {
            File f = getLockFile();
            if (f.exists()) {
                BufferedReader r = new BufferedReader(new FileReader(f));
                String line = r.readLine();
                r.close();
                if (line != null && !line.isEmpty()) {
                    long lastMs = Long.parseLong(line.trim());
                    if (now - lastMs < TRIGGER_COOLDOWN_MS) {
                        Log.d(TAG, "文件锁：距上次 " + (now - lastMs) + "ms，跳过");
                        return false;
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "读锁文件失败: " + e.getMessage());
        }

        sLastTriggerTime = now;
        try {
            File f = getLockFile();
            FileWriter w = new FileWriter(f);
            w.write(String.valueOf(now));
            w.close();
            f.setReadable(true, false);
            Log.d(TAG, "已写入锁文件: " + now);
        } catch (Exception e) {
            Log.w(TAG, "写锁文件失败: " + e.getMessage());
        }

        return true;
    }

    // ============================================================
    // 普通模式执行
    // ============================================================

    private void executeNormalActions() {
        handler.post(() -> {
            String pkg = protectionState.protectedPackage;
            if (pkg == null || pkg.isEmpty()) {
                Toast.makeText(this, "未设置保护应用", Toast.LENGTH_SHORT).show();
                return;
            }

            TriggerConfig cfg = currentConfig();
            final List<String> actions = new ArrayList<>(cfg.actions);
            if (actions.isEmpty()) actions.add(TriggerConfigManager.ACTION_DISABLE);

            Log.i(TAG, "普通模式执行: pkg=" + pkg + " actions=" + actions);

            if (actions.contains("safe_mode")) {
                Log.i(TAG, "★ 触发 safe_mode 切换");
                try {
                    mio.lock.kill.core.safemode.FakeSafeModeManager.INSTANCE.toggle(this);
                } catch (Exception e) {
                    Log.e(TAG, "safe_mode 切换失败: " + e.getMessage());
                }
            }

            final List<String> pkgActions = new ArrayList<>();
            for (String a : actions) {
                if (!"safe_mode".equals(a)) pkgActions.add(a);
            }

            if (pkgActions.isEmpty()) {
                Log.i(TAG, "只有 safe_mode，不再执行其他动作");
                return;
            }

            new Thread(() -> {
                boolean anySuccess = false;
                for (String action : pkgActions) {
                    boolean ok = actionExecutor.executeForPackage(pkg, action);
                    Log.i(TAG, "  action=" + action + " result=" + ok);
                    if (ok) anySuccess = true;
                }

                final boolean success = anySuccess;
                handler.post(() -> {
                    if (success) {
                        Toast.makeText(this, "已执行 " + pkg, Toast.LENGTH_SHORT).show();
                        sendBlockEffectBroadcast(effectTypeFor(pkgActions), 1, pkg);
                    } else {
                        Toast.makeText(this, "执行失败，请检查权限", Toast.LENGTH_LONG).show();
                    }
                });
            }).start();
        });
    }

    // ============================================================
    // 全面模式执行
    // ============================================================

    private void executeFullProtection() {
        handler.post(() -> new Thread(() -> {
            List<String> thirdPartyApps = getThirdPartyApps();
            if (thirdPartyApps.isEmpty()) {
                handler.post(() -> Toast.makeText(this, "未找到第三方应用", Toast.LENGTH_SHORT).show());
                return;
            }

            final String targetPackage = protectionState.currentForegroundPackage;

            TriggerConfig cfg = currentConfig();
            final List<String> actions = new ArrayList<>(cfg.actions);
            if (actions.isEmpty()) actions.add(TriggerConfigManager.ACTION_DISABLE);

            Log.i(TAG, "全面模式执行: apps=" + thirdPartyApps.size() + " actions=" + actions);

            if (actions.contains("safe_mode")) {
                Log.i(TAG, "★ 触发 safe_mode 切换");
                try {
                    mio.lock.kill.core.safemode.FakeSafeModeManager.INSTANCE.toggle(this);
                } catch (Exception e) {
                    Log.e(TAG, "safe_mode 切换失败: " + e.getMessage());
                }
            }

            final List<String> pkgActions = new ArrayList<>();
            for (String a : actions) {
                if (!"safe_mode".equals(a)) pkgActions.add(a);
            }

            if (pkgActions.isEmpty()) {
                Log.i(TAG, "只有 safe_mode，不再执行其他动作");
                handler.post(() -> {
                    String actionBroadcast = getPackageName() + ".FULL_PROTECTION_RESULT";
                    Intent intent = new Intent(actionBroadcast);
                    intent.putExtra("success", true);
                    intent.putExtra("count", 0);
                    LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
                });
                return;
            }

            boolean success = false;
            for (String action : pkgActions) {
                boolean ok = actionExecutor.executeForAll(thirdPartyApps, action);
                Log.i(TAG, "  batch action=" + action + " result=" + ok);
                if (ok) success = true;
            }

            final boolean finalSuccess = success;
            final int appCount = thirdPartyApps.size();

            handler.post(() -> {
                String actionBroadcast = getPackageName() + ".FULL_PROTECTION_RESULT";
                Intent intent = new Intent(actionBroadcast);
                intent.putExtra("success", finalSuccess);
                intent.putExtra("count", appCount);
                LocalBroadcastManager.getInstance(this).sendBroadcast(intent);

                if (finalSuccess && appCount > 0) {
                    sendBlockEffectBroadcast(effectTypeFor(pkgActions), appCount, "");
                    jumpBackToApp(targetPackage);
                }
            });
        }).start());
    }

    private void sendBlockEffectBroadcast(String type, int count, String pkg) {
        try {
            Intent intent = new Intent("mio.lock.kill.BLOCK_EFFECT");
            intent.setPackage(getPackageName());
            intent.putExtra("type", type);
            intent.putExtra("count", count);
            intent.putExtra("pkg", pkg);
            sendBroadcast(intent);
            Log.i(TAG, "★ 已发送 BLOCK_EFFECT: type=" + type + " count=" + count + " pkg=" + pkg);
        } catch (Exception e) {
            Log.e(TAG, "发送广播失败: " + e.getMessage());
        }
    }

    // ============================================================
    // 辅助
    // ============================================================

    private TriggerConfig currentConfig() {
        return protectionState.isFullProtection
                ? triggerConfigManager.getFull()
                : triggerConfigManager.getNormal();
    }

    private String effectTypeFor(List<String> actions) {
        if (actions.contains(TriggerConfigManager.ACTION_DELETE)) return "delete";
        if (actions.contains(TriggerConfigManager.ACTION_DISABLE)
                || actions.contains(TriggerConfigManager.ACTION_FREEZE)
                || actions.contains(TriggerConfigManager.ACTION_SUSPEND)) return "disable";
        return "delete";
    }

    private void jumpBackToApp(String fromPackage) {
        try {
            if (!settingsPrefs.isRedirectAfterBlock()) return;

            String selfPackage = getPackageName();
            if (selfPackage.equals(protectionState.currentForegroundPackage)) return;

            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
        } catch (Exception ignored) {}
    }

    private List<String> getThirdPartyApps() {
        List<String> thirdPartyApps = new ArrayList<>();
        android.content.pm.PackageManager pm = getPackageManager();
        String selfPackage = getPackageName();

        List<android.content.pm.ApplicationInfo> apps =
                pm.getInstalledApplications(android.content.pm.PackageManager.GET_META_DATA);

        for (android.content.pm.ApplicationInfo appInfo : apps) {
            String packageName = appInfo.packageName;
            if (packageName.equals(selfPackage)) continue;
            if ((appInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (whitelistManager.contains(packageName)) continue;
            thirdPartyApps.add(packageName);
        }
        return thirdPartyApps;
    }

    /**
     * 启动自愈守护。
     *
     * 守护脚本跑在独立 Shell 进程里，负责在应用被强停、被冻结后恢复，
     * 以及处置恶意的同类工具。只在配置允许且有提权通道时启动。
     */
    /**
     * 启动自愈守护。
     *
     * 守护脚本跑在独立 Shell 进程里，负责在应用被强停、被冻结后恢复，
     * 以及处置恶意的同类工具。只在配置允许且有提权通道时启动。
     *
     * ★ 必须放后台线程。
     *
     * 这个方法由 onServiceConnected() 直接调用 —— 也就是主线程。
     * 里面 ProtectCenter.start() 会走一串同步 Shell 命令：
     *   写 4 个脚本（每次 su 约 70ms）+ 各脚本 Thread.sleep(1000)
     * 主线程直接被卡 5 秒以上，系统判定 ANR，Activity 立刻闪退。
     *
     * 实测堆栈（/data/anr）：
     *   MyAccessibilityService.onServiceConnected
     *     → ProtectCenter.start
     *       → ProtectQuarantine.start → Thread.sleep
     */
    private void startGuardIfNeeded() {
        new Thread(() -> {
            try {
                if (!mio.lock.kill.core.protect.ProtectCenter.INSTANCE.start(
                        MyAccessibilityService.this)) {
                    Log.i(TAG, "guard: 无提权通道，跳过启动");
                }
            } catch (Throwable t) {
                Log.e(TAG, "guard: 启动失败", t);
            }
        }, "guard-bootstrap").start();
    }

    // ============================================================
    // 对外 public API
    // ============================================================

    public static MyAccessibilityService getInstance() {
        return instance;
    }

    public boolean isProtectionActive() {
        return protectionState.isProtectionActive;
    }

    public boolean isFullProtection() {
        return protectionState.isFullProtection;
    }

    public boolean isBlockVolume() {
        return settingsPrefs.isBlockVolume();
    }

    public boolean isShowBlockEffect() {
        return settingsPrefs.isShowBlockEffect();
    }

    public boolean isKeyVibrateFeedback() {
        return settingsPrefs.isKeyVibrateFeedback();
    }

    public String getCurrentForegroundPackage() {
        return protectionState.currentForegroundPackage;
    }

    public String getCurrentForegroundPackageV2() {
        try {
            android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                CharSequence pkg = root.getPackageName();
                if (pkg != null && pkg.length() > 0) {
                    String p = pkg.toString();
                    if (!isSystemOrLauncherPackage(p)) return p;
                }
            }
        } catch (Throwable ignored) {}
        try {
            String out = mio.lock.kill.core.shell.ShizukuCommandRunner.INSTANCE.execute(
                "dumpsys window 2>/dev/null | grep -m1 mCurrentFocus"
            );
            if (out != null && out.length() > 0) {
                int idx = out.indexOf(47);
                if (idx > 0) {
                    String s = out.substring(0, idx);
                    int sp = s.lastIndexOf(32);
                    if (sp >= 0) s = s.substring(sp + 1);
                    s = s.trim();
                    if (s.length() > 0 && s.indexOf(46) >= 0 && !isSystemOrLauncherPackage(s)) return s;
                }
            }
        } catch (Throwable ignored) {}
        String fallback = protectionState.currentForegroundPackage;
        if (fallback != null && fallback.length() > 0 && !isSystemOrLauncherPackage(fallback)) return fallback;
        return "";
    }

    private boolean isSystemOrLauncherPackage(String pkg) {
        if (pkg == null || pkg.length() == 0) return true;
        if (pkg.equals("android") || pkg.equals(getPackageName())) return true;
        if (pkg.startsWith("com.android.")) return true;
        if (pkg.startsWith("com.oplus.") || pkg.startsWith("com.coloros.") ||
            pkg.startsWith("com.hihonor.") || pkg.startsWith("com.huawei.") ||
            pkg.startsWith("com.miui.") || pkg.startsWith("com.vivo.") ||
            pkg.startsWith("com.samsung.") || pkg.startsWith("com.sec.") ||
            pkg.startsWith("com.oneplus.") || pkg.startsWith("com.realme.")) return true;
        try {
            android.content.pm.ApplicationInfo info = getPackageManager().getApplicationInfo(pkg, 0);
            if ((info.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) return true;
        } catch (Throwable ignored) { return true; }
        try {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_HOME);
            java.util.List<android.content.pm.ResolveInfo> list = getPackageManager()
                .queryIntentActivities(intent, 0);
            for (android.content.pm.ResolveInfo ri : list) {
                if (ri.activityInfo != null && pkg.equals(ri.activityInfo.packageName)) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public boolean isRootAuthorized() {
        try {
            Process process = Runtime.getRuntime().exec("su");
            java.io.DataOutputStream os = new java.io.DataOutputStream(process.getOutputStream());
            os.writeBytes("exit\n");
            os.flush();
            return process.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean isShizukuAuthorized() {
        try {
            return roro.stellar.Stellar.INSTANCE.pingBinder() &&
        roro.stellar.Stellar.INSTANCE.checkSelfPermission("stellar");
        } catch (Exception e) {
            return false;
        }
    }

    public void startProtection(String packageName) {
        Log.i(TAG, "startProtection: pkg=" + packageName);
        protectionState.protectedPackage = (packageName != null) ? packageName : "";
        protectionState.isProtectionActive = true;
        protectionState.isFullProtection = protectionPrefs.isFullProtection();

        whitelistManager.load();
        triggerConfigManager.load(this);
        keyEventCounter.reset();
        updateShakeListening();
    }

    public void stopProtection() {
        Log.i(TAG, "stopProtection");
        protectionState.stopProtection();
        keyEventCounter.reset();
        updateShakeListening();
    }

    public void setFullProtection(boolean enabled) {
        if (protectionState.isFullProtection == enabled) return;
        Log.i(TAG, "setFullProtection: " + enabled);
        protectionState.isFullProtection = enabled;
        protectionPrefs.setFullProtection(enabled);
        keyEventCounter.reset();
        updateShakeListening();
    }

    public void setBlockVolume(boolean enabled) {
        settingsPrefs.setBlockVolume(enabled);
    }

    public void setShowBlockEffect(boolean enabled) {
        settingsPrefs.setShowBlockEffect(enabled);
    }

    public void setKeyVibrateFeedback(boolean enabled) {
        settingsPrefs.setKeyVibrateFeedback(enabled);
    }

    public void setWhitelist(Set<String> whitelist) {
        whitelistManager.setWhitelist(whitelist);
    }

    public void addToWhitelist(String packageName) {
        whitelistManager.add(packageName);
    }

    public void removeFromWhitelist(String packageName) {
        whitelistManager.remove(packageName);
    }

    public List<String> getWhitelist() {
        return whitelistManager.getAll();
    }

    public void reloadTriggerConfigs() {
        Log.i(TAG, "★ reloadTriggerConfigs");
        triggerConfigManager.load(this);
        updateShakeListening();
    }

    // ============================================================
    // ★ 病毒警告全屏红框
    // ============================================================

    public void showVirusAlert(String appName, String pkg, String summary, boolean confirmed,
                              String actionType, int delaySec) {
        Log.i(TAG, "showVirusAlert: pkg=" + pkg + " confirmed=" + confirmed
                + " action=" + actionType + " delay=" + delaySec);
        dismissVirusAlert();

        try {
            android.view.WindowManager wm = (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
            virusAlertWm = wm;

            int accentColor = 0xFFFF1744;
            try {
                accentColor = getResources().getColor(android.R.color.system_accent1_500, null);
            } catch (Throwable t) {}

            android.widget.FrameLayout root = new android.widget.FrameLayout(this);
            root.setBackgroundColor(0xF2FFFFFF);

            android.widget.LinearLayout card = new android.widget.LinearLayout(this);
            card.setOrientation(android.widget.LinearLayout.VERTICAL);
            int pad = (int) (getResources().getDisplayMetrics().density * 24);
            card.setPadding(pad, pad, pad, pad);

            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setColor(0xFFFFFFFF);
            bg.setCornerRadius(getResources().getDisplayMetrics().density * 28);
            card.setBackground(bg);
            card.setElevation(getResources().getDisplayMetrics().density * 6);

            android.widget.TextView title = new android.widget.TextView(this);
            title.setText(confirmed ? "检测到病毒" : "检测到疑似风险");
            title.setTextColor(accentColor);
            title.setTextSize(24);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(title);

            android.widget.TextView appTv = new android.widget.TextView(this);
            appTv.setText(appName);
            appTv.setTextColor(0xFF1A1A1A);
            appTv.setTextSize(18);
            appTv.setPadding(0, pad / 2, 0, 0);
            card.addView(appTv);

            android.widget.TextView pkgTv = new android.widget.TextView(this);
            pkgTv.setText(pkg);
            pkgTv.setTextColor(0xFF888888);
            pkgTv.setTextSize(13);
            card.addView(pkgTv);

            android.widget.TextView sumTv = new android.widget.TextView(this);
            sumTv.setText(summary);
            sumTv.setTextColor(0xFF444444);
            sumTv.setTextSize(14);
            sumTv.setPadding(0, pad / 2, 0, 0);
            card.addView(sumTv);

            final boolean doUninstall = "force_uninstall".equals(actionType);

            final android.widget.Button actionBtn = new android.widget.Button(this);
            if (doUninstall) {
                int sec = delaySec;
                actionBtn.setText(sec <= 0 ? "强力卸载" : ("强力卸载 (" + sec + "s)"));
                actionBtn.setTextColor(0xFFFFFFFF);
                android.graphics.drawable.GradientDrawable btnBg = new android.graphics.drawable.GradientDrawable();
                btnBg.setColor(accentColor);
                btnBg.setCornerRadius(getResources().getDisplayMetrics().density * 20);
                actionBtn.setBackground(btnBg);
                android.widget.LinearLayout.LayoutParams btnLp = new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
                btnLp.topMargin = pad;
                actionBtn.setLayoutParams(btnLp);
                actionBtn.setPadding(0, pad / 2, 0, pad / 2);
                actionBtn.setOnClickListener(v -> {
                    Log.i(TAG, "★ 用户点击强力卸载");
                    doForceUninstall(pkg);
                });
                card.addView(actionBtn);
            }

            final android.widget.Button closeBtn = new android.widget.Button(this);
            closeBtn.setText("关闭警告");
            closeBtn.setTextColor(0xFF888888);
            android.graphics.drawable.GradientDrawable closeBg = new android.graphics.drawable.GradientDrawable();
            closeBg.setColor(0xFFEEEEEE);
            closeBg.setCornerRadius(getResources().getDisplayMetrics().density * 20);
            closeBtn.setBackground(closeBg);
            android.widget.LinearLayout.LayoutParams closeLp = new android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
            closeLp.topMargin = (int) (getResources().getDisplayMetrics().density * 8);
            closeBtn.setLayoutParams(closeLp);
            closeBtn.setPadding(0, pad / 2, 0, pad / 2);
            closeBtn.setOnClickListener(v -> {
                Log.i(TAG, "★ 用户点击关闭");
                dismissVirusAlert();
            });
            card.addView(closeBtn);

            android.widget.FrameLayout.LayoutParams cardLp = new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT);
            cardLp.gravity = android.view.Gravity.CENTER;
            int margin = (int) (getResources().getDisplayMetrics().density * 24);
            cardLp.leftMargin = margin;
            cardLp.rightMargin = margin;
            root.addView(card, cardLp);

            virusAlertView = root;

            int type = android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
            android.view.WindowManager.LayoutParams params = new android.view.WindowManager.LayoutParams(
                    android.view.WindowManager.LayoutParams.MATCH_PARENT,
                    android.view.WindowManager.LayoutParams.MATCH_PARENT,
                    type,
                    android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    android.graphics.PixelFormat.TRANSLUCENT);
            params.gravity = android.view.Gravity.TOP | android.view.Gravity.START;
            wm.addView(root, params);
            Log.i(TAG, "showVirusAlert: addView 成功");

            if (doUninstall && delaySec > 0) {
                if (virusActionTimer != null) virusActionTimer.cancel();
                virusActionTimer = new android.os.CountDownTimer(delaySec * 1000L, 1000L) {
                    @Override
                    public void onTick(long ms) {
                        int s = (int) (ms / 1000L);
                        actionBtn.setText("强力卸载 (" + s + "s)");
                    }
                    @Override
                    public void onFinish() {
                        Log.i(TAG, "★ 倒计时结束，自动强力卸载");
                        doForceUninstall(pkg);
                    }
                };
                virusActionTimer.start();
            } else if (doUninstall) {
                Log.i(TAG, "★ 立即执行强力卸载");
                handler.postDelayed(() -> doForceUninstall(pkg), 500L);
            }

        } catch (Exception e) {
            Log.e(TAG, "showVirusAlert 失败: " + e.getMessage(), e);
        }
    }

    private void doForceUninstall(String pkg) {
        new Thread(() -> {
            try {
                boolean ok = mio.lock.kill.core.scan.ScanEngine.INSTANCE.forceUninstall(this, pkg);
                Log.i(TAG, "doForceUninstall: " + pkg + " -> " + ok);
                handler.post(() -> {
                    Toast.makeText(this, ok ? "已为你删除病毒" : "强力卸载失败", Toast.LENGTH_LONG).show();
                    dismissVirusAlert();
                });
            } catch (Throwable t) {
                Log.e(TAG, "doForceUninstall 失败: " + t.getMessage());
                handler.post(() -> dismissVirusAlert());
            }
        }).start();
    }

    public void dismissVirusAlert() {
        Log.i(TAG, "dismissVirusAlert: view=" + (virusAlertView != null));
        if (virusActionTimer != null) {
            virusActionTimer.cancel();
            virusActionTimer = null;
        }
        try {
            if (virusAlertView != null) {
                android.view.WindowManager wm = (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
                wm.removeViewImmediate(virusAlertView);
            }
        } catch (Exception e) {
            Log.e(TAG, "dismissVirusAlert 失败: " + e.getMessage());
            try {
                if (virusAlertView != null) {
                    android.view.WindowManager wm = (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
                    wm.removeView(virusAlertView);
                }
            } catch (Exception e2) {}
        } finally {
            virusAlertView = null;
            virusAlertWm = null;
        }
    }

    // ============================================================
    // 无线调试配对：从系统配对弹窗里读取配对码与配对端口
    // ============================================================

    /**
     * 读取系统"与设备配对"弹窗里的六位配对码。
     *
     * 实测（Android 16 / ColorOS）节点：
     *   view_id = pairing_code   text = 027389
     *   view_id = ip_addr        text = 127.0.0.1:40141
     *
     * 优先按 view_id 精确取；取不到再退回"整窗找六位数字"的兜底策略。
     *
     * @return [配对码, "ip:port"]，任一缺失返回 null
     */
    /** 暴露当前窗口根节点，供配对流程读取界面（getRootInActiveWindow 是 protected） */
    public android.view.accessibility.AccessibilityNodeInfo rootInActiveWindow() {
        try {
            return getRootInActiveWindow();
        } catch (Throwable t) {
            return null;
        }
    }

    public String[] readPairingInfo() {
        try {
            android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return null;

            String code = null;
            String addr = null;

            // 1) 精确按 view_id 取
            java.util.List<android.view.accessibility.AccessibilityNodeInfo> codeNodes =
                    root.findAccessibilityNodeInfosByViewId("com.android.settings:id/pairing_code");
            if (codeNodes != null && !codeNodes.isEmpty()) {
                code = safeText(codeNodes.get(0));
            }
            java.util.List<android.view.accessibility.AccessibilityNodeInfo> addrNodes =
                    root.findAccessibilityNodeInfosByViewId("com.android.settings:id/ip_addr");
            if (addrNodes != null && !addrNodes.isEmpty()) {
                addr = safeText(addrNodes.get(0));
            }

            // 2) 兜底：遍历整窗，按文本特征提取
            if (code == null || addr == null) {
                String[] scanned = scanForPairing(root, 0);
                if (code == null) code = scanned[0];
                if (addr == null) addr = scanned[1];
            }

            if (code == null || addr == null) return null;
            code = code.trim();
            addr = addr.trim();
            // 六位纯数字才算有效配对码
            if (code.length() != 6 || !code.matches("[0-9]{6}")) return null;
            if (!addr.contains(":")) return null;
            return new String[]{code, addr};
        } catch (Throwable t) {
            Log.e(TAG, "readPairingInfo 失败: " + t.getMessage());
            return null;
        }
    }

    private static String safeText(android.view.accessibility.AccessibilityNodeInfo n) {
        if (n == null) return null;
        CharSequence cs = n.getText();
        if (cs == null) cs = n.getContentDescription();
        if (cs == null) return null;
        String s = cs.toString().trim();
        return s.isEmpty() ? null : s;
    }

    /** 递归在窗口里找六位数字和 ip:port */
    private static String[] scanForPairing(android.view.accessibility.AccessibilityNodeInfo node, int depth) {
        String code = null;
        String addr = null;
        if (node == null || depth > 40) return new String[]{null, null};

        String t = safeText(node);
        if (t != null) {
            if (t.matches("[0-9]{6}")) {
                code = t;
            } else if (t.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}:[0-9]{1,5}")) {
                addr = t;
            }
        }

        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            android.view.accessibility.AccessibilityNodeInfo child = null;
            try {
                child = node.getChild(i);
                if (child == null) continue;
                String[] sub = scanForPairing(child, depth + 1);
                if (code == null) code = sub[0];
                if (addr == null) addr = sub[1];
                if (code != null && addr != null) break;
            } finally {
                if (child != null) child.recycle();
            }
        }
        return new String[]{code, addr};
    }
}
