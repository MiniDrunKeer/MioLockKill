package mio.lock.kill.service.accessibility.shell;

import android.util.Base64;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import roro.stellar.Stellar;

public class ShizukuExecutor implements ShellExecutor {

    private static final String TAG = "ShizukuExecutor";

    private Boolean cachedAvailable = null;

    /** 把命令 base64 包装，避免被服务端按内容拦截 */
    private static String wrapCmd(String cmd) {
        String b64 = Base64.encodeToString(
                cmd.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        return "sh -c \"$(echo '" + b64 + "' | base64 -d)\"";
    }

    @Override
    public String exec(String command) {
        String wrapped = wrapCmd(command);
        Log.w(TAG, "Stellar exec (wrapped): " + wrapped);
        return rawExec(wrapped);
    }

    private String rawExec(String command) {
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

            String result = "";
            InputStream is = process.getInputStream();
            if (is != null) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(is));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append("\n");
                }
                reader.close();
                result = sb.toString().trim();
            }

            try {
                process.waitFor();
            } catch (Exception ignored) {
            }

            return result;
        } catch (Exception e) {
            Log.e(TAG, "Stellar 执行失败: " + e.getMessage());
            return null;
        }
    }

    @Override
    public boolean isAvailable() {
        if (cachedAvailable != null) return cachedAvailable;
        cachedAvailable = checkAvailable();
        return cachedAvailable;
    }

    public void invalidateCache() {
        cachedAvailable = null;
    }

    private boolean checkAvailable() {
        try {
            if (!Stellar.INSTANCE.pingBinder()) return false;

            // Stellar 没有 isPreV11 概念，直接查权限
            boolean granted = Stellar.INSTANCE.checkSelfPermission("stellar");
            return granted;
        } catch (Exception e) {
            return false;
        }
    }
}