package mio.lock.kill.service.accessibility.shell;

import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;

/**
 * 无特权 fallback 通道。
 *
 * 用当前 App 的 uid 执行 sh -c，没有特权，多数 pm/am 命令会失败，
 * 但保留作为最后的兜底。
 */
public class RuntimeExecutor implements ShellExecutor {

    private static final String TAG = "RuntimeExecutor";

    @Override
    public String exec(String command) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"sh", "-c", command});
            String out = readAll(p.getInputStream());
            String err = readAll(p.getErrorStream());
            int code = p.waitFor();

            if (code == 0) return out;
            Log.w(TAG, "runtime 命令非 0 退出: code=" + code + ", err=" + err);
            return "ERROR: " + err;
        } catch (Exception e) {
            Log.e(TAG, "runtime 执行失败: " + e.getMessage());
            return null;
        }
    }

    @Override
    public boolean isAvailable() {
        // 总是可用（虽然没权限，但至少能尝试）
        return true;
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