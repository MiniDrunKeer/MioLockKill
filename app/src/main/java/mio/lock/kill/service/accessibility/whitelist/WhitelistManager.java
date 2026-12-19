package mio.lock.kill.service.accessibility.whitelist;

import android.content.Context;
import android.util.Log;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import mio.lock.kill.service.accessibility.config.ProtectionPrefsManager;

/**
 * 白名单管理。
 *
 * 内存里维护一份 builtin + user 合并后的 whitelistApps。
 * 每次变更同步写回 protection_prefs 的 user_whitelist（builtin 不动）。
 */
public class WhitelistManager {

    private static final String TAG = "WhitelistManager";

    private final ProtectionPrefsManager prefs;
    private Set<String> whitelistApps = new HashSet<>();

    public WhitelistManager(Context ctx) {
        this.prefs = new ProtectionPrefsManager(ctx);
    }

    // ============================================================
    // 读取
    // ============================================================

    /** 从 prefs 重新加载（builtin + user 合并） */
    public void load() {
        Set<String> builtin = prefs.getBuiltinWhitelist();
        Set<String> user = prefs.getUserWhitelist();
        whitelistApps = new HashSet<>();
        whitelistApps.addAll(builtin);
        whitelistApps.addAll(user);
        Log.i(TAG, "白名单加载: " + whitelistApps.size() + " 个");
    }

    public boolean contains(String pkg) {
        return pkg != null && whitelistApps.contains(pkg);
    }

    public List<String> getAll() {
        return new ArrayList<>(whitelistApps);
    }

    public int size() {
        return whitelistApps.size();
    }

    // ============================================================
    // 写
    // ============================================================

    /** 整体替换（一般从 UI 传过来时用） */
    public void setWhitelist(Set<String> wl) {
        this.whitelistApps = (wl != null) ? new HashSet<>(wl) : new HashSet<>();
    }

    public void add(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        if (whitelistApps.add(pkg)) {
            saveUserWhitelist();
            Log.i(TAG, "白名单添加: " + pkg);
        }
    }

    public void remove(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        if (whitelistApps.remove(pkg)) {
            saveUserWhitelist();
            Log.i(TAG, "白名单移除: " + pkg);
        }
    }

    /** 把当前 whitelistApps 减去 builtin，剩下的写回 user_whitelist */
    private void saveUserWhitelist() {
        Set<String> builtin = prefs.getBuiltinWhitelist();
        Set<String> userWhitelist = new HashSet<>(whitelistApps);
        userWhitelist.removeAll(builtin);
        prefs.setUserWhitelist(userWhitelist);
    }
}