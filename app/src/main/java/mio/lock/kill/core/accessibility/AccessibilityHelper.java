package mio.lock.kill.core.accessibility;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import mio.lock.kill.ui.common.viewmodel.log.Log;
import android.view.accessibility.AccessibilityManager;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.List;

import roro.stellar.Stellar;

public class AccessibilityHelper {
    private static final String TAG = "AccessibilityHelper";

    private static final String ACCESSIBILITY_SERVICE_CLASS = "mio.lock.kill.MyAccessibilityService";

    private static final long READY_TIMEOUT_MS = 3000L;
    private static final long READY_POLL_INTERVAL_MS = 150L;

    public static class EnableFailedException extends Exception {
        public final String reason;
        public EnableFailedException(String reason) {
            super(reason);
            this.reason = reason;
        }
    }

    private final Context context;
    private final Handler mainHandler;

    public AccessibilityHelper(Context context) {
        this.context = context;
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    private String getAccessibilityServiceComponentName() {
        return context.getPackageName() + "/" + ACCESSIBILITY_SERVICE_CLASS;
    }

    public void enableAccessibilitySmart() throws EnableFailedException {
        if (isAccessibilityServiceEnabled()) {
            Log.i(TAG, "无障碍已开启");
            return;
        }

        boolean shizukuOk = isShizukuAuthorized();
        boolean rootOk = isRootAuthorized();

        if (shizukuOk) {
            Log.i(TAG, "使用 Stellar 方式");
            writeConfigViaShizuku(shizukuOk, rootOk);
        } else if (rootOk) {
            Log.i(TAG, "使用 Root 方式");
            writeConfigViaRoot(rootOk);
        } else {
            String reason = "无可用授权通道\n"
                    + "• Stellar 授权: false\n"
                    + "• Root 授权: false\n"
                    + "• 请先授予 Stellar 或 Root 权限";
            Log.w(TAG, "无授权，自动启动失败");
            throw new EnableFailedException(reason);
        }

        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < READY_TIMEOUT_MS) {
            try {
                Thread.sleep(READY_POLL_INTERVAL_MS);
            } catch (InterruptedException ignored) {}

            if (isAccessibilityServiceEnabled()) {
                return;
            }
        }

        String reason = "无障碍配置已写入，但 3 秒内服务未就绪\n"
                + "• 目标服务: " + getAccessibilityServiceComponentName() + "\n"
                + "• 可能原因：系统安全限制 / 服务崩溃 / 服务被禁用\n"
                + "• 建议：稍等几秒后再试一次";
        Log.e(TAG, "✗ 服务未就绪");
        throw new EnableFailedException(reason);
    }

    public boolean isShizukuAuthorized() {
        try {
            boolean ping = Stellar.INSTANCE.pingBinder();
            boolean granted = Stellar.INSTANCE.checkSelfPermission("stellar");
            return ping && granted;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean isRootAuthorized() {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "exit"});
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * ★ 直接调用 roro.stellar.Stellar.newProcess，不再反射 rikka.shizuku
     */
    private String executeViaStellar(String command) {
        try {
            if (!Stellar.INSTANCE.pingBinder()) {
                Log.e(TAG, "Stellar binder 未连接");
                return null;
            }
            Process process = Stellar.INSTANCE.newProcess(
                    new String[]{"sh", "-c", command}, null, null
            );
            if (process == null) {
                Log.e(TAG, "Stellar.newProcess 返回 null");
                return null;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            StringBuilder result = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line).append("\n");
            }
            reader.close();
            process.waitFor();
            return result.toString().trim();
        } catch (Exception e) {
            Log.e(TAG, "Stellar 执行失败: " + command, e);
            return null;
        }
    }

    private void writeConfigViaShizuku(boolean shizukuOk, boolean rootOk) throws EnableFailedException {
        String serviceName = getAccessibilityServiceComponentName();

        String current = executeViaStellar("settings get secure enabled_accessibility_services");
        String cleanCurrent = (current == null || "null".equals(current.trim())) ? "" : current.trim();

        java.util.Set<String> serviceSet = new java.util.LinkedHashSet<>();
        if (!cleanCurrent.isEmpty()) {
            for (String s : cleanCurrent.split(":")) {
                if (s != null && !s.trim().isEmpty()) {
                    serviceSet.add(s.trim());
                }
            }
        }
        serviceSet.add(serviceName);
        String joined = String.join(":", serviceSet);

        executeViaStellar("settings delete secure enabled_accessibility_services");
        try { Thread.sleep(150); } catch (InterruptedException ignored) {}

        executeViaStellar("settings put secure enabled_accessibility_services '" + joined + "'");
        try { Thread.sleep(150); } catch (InterruptedException ignored) {}

        executeViaStellar("settings put secure accessibility_enabled 0");
        try { Thread.sleep(200); } catch (InterruptedException ignored) {}
        executeViaStellar("settings put secure accessibility_enabled 1");
        try { Thread.sleep(200); } catch (InterruptedException ignored) {}

        String verify = executeViaStellar("settings get secure enabled_accessibility_services");

        if (verify != null && verify.contains(serviceName)) {
            return;
        }

        Log.e(TAG, "✗ Stellar 配置写入失败");

        if (rootOk) {
            Log.i(TAG, "回退到 Root 方式");
            writeConfigViaRoot(rootOk);
            return;
        }

        String reason = "Stellar 通道写入失败\n"
                + "• 目标服务: " + serviceName + "\n"
                + "• 当前已开启: " + (current == null ? "读取失败" : current) + "\n"
                + "• 写入后验证: " + (verify == null ? "读取失败" : verify);
        throw new EnableFailedException(reason);
    }

    private void writeConfigViaRoot(boolean rootOk) throws EnableFailedException {
        if (!rootOk) {
            throw new EnableFailedException(
                    "Root 通道不可用\n"
                    + "• isRootAuthorized 返回 false"
            );
        }

        String serviceName = getAccessibilityServiceComponentName();

        try {
            String current = runSu("settings get secure enabled_accessibility_services");
            String cleanCurrent = (current == null || "null".equals(current.trim())) ? "" : current.trim();

            java.util.Set<String> serviceSet = new java.util.LinkedHashSet<>();
            if (!cleanCurrent.isEmpty()) {
                for (String s : cleanCurrent.split(":")) {
                    if (s != null && !s.trim().isEmpty()) {
                        serviceSet.add(s.trim());
                    }
                }
            }
            serviceSet.add(serviceName);
            String joined = String.join(":", serviceSet);

            runSu("settings delete secure enabled_accessibility_services");
            try { Thread.sleep(150); } catch (InterruptedException ignored) {}

            runSu("settings put secure enabled_accessibility_services '" + joined + "'");
            try { Thread.sleep(150); } catch (InterruptedException ignored) {}

            runSu("settings put secure accessibility_enabled 0");
            try { Thread.sleep(200); } catch (InterruptedException ignored) {}
            runSu("settings put secure accessibility_enabled 1");
            try { Thread.sleep(200); } catch (InterruptedException ignored) {}

            String verify = runSu("settings get secure enabled_accessibility_services");

            if (verify != null && verify.contains(serviceName)) {
                return;
            }

            String reason = "Root 通道写入失败\n"
                    + "• 目标服务: " + serviceName + "\n"
                    + "• 写入前: " + (current == null ? "读取失败" : current) + "\n"
                    + "• 写入值: " + joined + "\n"
                    + "• 写入后: " + (verify == null ? "读取失败" : verify) + "\n"
                    + "• 可能是 MIUI / HyperOS / ColorOS 等定制系统的安全限制";
            Log.e(TAG, "✗ Root 写入失败");
            throw new EnableFailedException(reason);

        } catch (EnableFailedException e) {
            throw e;
        } catch (Exception e) {
            Log.e(TAG, "Root 写入异常", e);
            throw new EnableFailedException(
                    "Root 通道异常\n"
                    + "• 异常: " + e.getClass().getSimpleName() + ": " + e.getMessage()
            );
        }
    }

    private String runSu(String command) {
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"su", "-c", command});

            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            reader.close();
            process.waitFor();
            return sb.toString().trim();
        } catch (Exception e) {
            Log.w(TAG, "runSu 失败: " + command + " → " + e.getMessage());
            return null;
        }
    }

    public boolean isAccessibilityServiceEnabled() {
        AccessibilityManager am = (AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        List<AccessibilityServiceInfo> enabledServices = am.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_ALL_MASK);

        String targetClassName = "mio.lock.kill.MyAccessibilityService";
        String targetPackage = context.getPackageName();

        for (AccessibilityServiceInfo service : enabledServices) {
            ComponentName component = ComponentName.unflattenFromString(service.getId());
            if (component != null) {
                if (targetPackage.equals(component.getPackageName()) &&
                    targetClassName.equals(component.getClassName())) {
                    return true;
                }
            }
        }
        return false;
    }

    public void openAccessibilitySettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception e) {
            showToast("无法打开无障碍设置");
        }
    }

    private void showToast(String message) {
        mainHandler.post(() -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show());
    }
}