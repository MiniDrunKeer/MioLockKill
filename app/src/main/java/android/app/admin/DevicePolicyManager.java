package android.app.admin;

import android.content.ComponentName;
import java.util.List;
import java.util.ArrayList;

public class DevicePolicyManager {
    // 常量
    public static final String ACTION_DEVICE_OWNER_CHANGED = "android.app.action.DEVICE_OWNER_CHANGED";
    public static final String ACTION_PROFILE_OWNER_CHANGED = "android.app.action.PROFILE_OWNER_CHANGED";
    public static final int PERMISSION_GRANT_STATE_GRANTED = 0;

    // 状态判断
    public boolean isDeviceOwnerApp(String packageName) { return false; }
    public boolean isProfileOwnerApp(String packageName) { return false; }

    // 列表获取
    public List<ComponentName> getActiveAdmins() { return null; }

    // 授权与权限管理
    public void setDelegatedScopes(ComponentName admin, String delegatePackage, List<String> scopes) {}
    public void setPermissionGrantState(ComponentName admin, String packageName, String permission, int grantState) {}
    public boolean setUninstallBlocked(ComponentName admin, String packageName, boolean uninstallBlocked) { return false; }
    
    // 获取授权范围（刚才缺的方法）
    public List<String> getDelegatedScopes(ComponentName admin, String delegatePackage) {
        return new ArrayList<>();
    }
    public void clearDeviceOwnerApp(String packageName) {}
}