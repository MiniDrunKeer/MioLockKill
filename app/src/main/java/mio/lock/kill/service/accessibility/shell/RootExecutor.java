package mio.lock.kill.service.accessibility.shell;

import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;

/**
 * Root 通道（修复版）。
 *
 * 修复点：
 * 1. 用 {@code su -c "command"} 一次执行，而不是开交互式 su 再写命令；
 * 2. 同时读 stdout 和 stderr，按退出码判断成功与否；
 * 3. 缓存 isAvailable()，避免每次执行都跑一遍 su；
 * 4. 失败时返回 "ERROR: ..."，让上层能识别。
 */
public class RootExecutor implements ShellExecutor {

    private static final String TAG = "RootExecutor";

    private Boolean cachedAvailable = null;

    @Override
    public String exec(String command) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", command});
            String out = readAll(p.getInputStream());
            String err = readAll(p.getErrorStream());
            int code = p.waitFor();

            if (code == 0) {
                return out;
            }
            Log.w(TAG, "root 命令非 0 退出: code=" + code + ", err=" + err);
            return "ERROR: " + err;
        } catch (Exception e) {
            Log.e(TAG, "root 执行失败: " + e.getMessage());
            return null;
        }
    }

    @Override
    public boolean isAvailable() {
        if (cachedAvailable != null) return cachedAvailable;
        cachedAvailable = checkSu();
        return cachedAvailable;
    }

    /** 用户改了 root 授权后调用 */
    public void invalidateCache() {
        cachedAvailable = null;
    }

    private boolean checkSu() {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "exit"});
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static String readAll(InputStream is) {
        if (is == null) return "";
        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(is));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            reader.close();
            return sb.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }
}