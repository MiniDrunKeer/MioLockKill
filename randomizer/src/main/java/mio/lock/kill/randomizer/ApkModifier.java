package mio.lock.kill.randomizer;


import android.content.Context;
import android.util.Log;

import com.reandroid.apk.ApkModule;
import com.reandroid.app.AndroidManifest;
import com.reandroid.archive.BlockInputSource;
import com.reandroid.arsc.chunk.xml.ResXmlDocument;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;

import java.io.File;
import java.io.IOException;

public class ApkModifier {
    private static final String TAG = "ApkModifier";


    private static String sModifiedFileProviderAuthority = null;
    private static String sModifiedShizukuAuthority = null;

    public static String getModifiedFileProviderAuthority() {
        return sModifiedFileProviderAuthority;
    }

    public static String getModifiedShizukuAuthority() {
        return sModifiedShizukuAuthority;
    }

    public interface ProgressCallback {
        void onProgress(int progress, String message);
    }


    public static String generateRandomPackageName(String oldPackageName) {
        java.util.Random random = new java.util.Random();
        String[] parts = oldPackageName.split("\\.");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(".");
            String part = parts[i];
            for (int j = 0; j < part.length(); j++) {
                sb.append((char) ('a' + random.nextInt(26)));
            }
        }
        return sb.toString();
    }


    public static String generateRandomAppName(int targetLength) {
        java.util.Random random = new java.util.Random();
        StringBuilder sb = new StringBuilder();
        sb.append((char) ('A' + random.nextInt(26)));
        for (int i = 1; i < targetLength; i++) {
            sb.append((char) ('a' + random.nextInt(26)));
        }
        return sb.toString();
    }


    public static File createModifiedApk(Context context, String apkPath,
                                         String oldPackage, String newPackage,
                                         String customAppName,
                                         ProgressCallback callback) throws IOException {
        sModifiedFileProviderAuthority = null;
        sModifiedShizukuAuthority = null;

        File outputDir = new File(context.getCacheDir(), "modified");
        if (outputDir.exists()) deleteRecursive(outputDir);
        outputDir.mkdirs();

        File newApkFile = new File(outputDir, "modified_" + System.currentTimeMillis() + ".apk");

        ApkModule apkModule = null;
        try {
            callback.onProgress(5, "加载APK文件...");
            apkModule = ApkModule.loadApkFile(new File(apkPath));
            Log.i(TAG, "✓ APK加载成功");

            callback.onProgress(30, "修改包名...");
            apkModule.setPackageName(newPackage);
            Log.i(TAG, "✓ 包名修改成功: " + newPackage);

            // ★ 1. 修复没改 DEX 导致的类名相对路径问题
            callback.onProgress(35, "修复组件类名...");
            ApkAuthorityResolver.fixManifestComponentNames(apkModule, oldPackage, newPackage);

            // ★ 2. 替换所有可能冲突的 authority
            String newShizukuAuth = newPackage + ".shizuku";
            String newFileProviderAuth = newPackage + ".fileprovider";
            String newConnectorAuth = newPackage + ".connector";
            String newStartupAuth = newPackage + ".androidx-startup";

            ApkAuthorityResolver.replaceAuthorityBySuffix(apkModule, ".shizuku", newShizukuAuth);
            ApkAuthorityResolver.replaceAuthorityBySuffix(apkModule, ".fileprovider", newFileProviderAuth);
            ApkAuthorityResolver.replaceAuthorityBySuffix(apkModule, ".connector", newConnectorAuth);
            ApkAuthorityResolver.replaceAuthorityBySuffix(apkModule, ".androidx-startup", newStartupAuth);

            ApkAuthorityResolver.replacePackageTag(apkModule, oldPackage, newPackage);

            // 自定义广播 action（<pkg>.action.XXX）也要跟着改。
            // 脚本用 "$PKG.action.ASK_PASSWORD" 发广播，
            // 如果 manifest 里还是旧名，广播就没人收（result=0），
            // 表现就是"脚本跑了但密码窗不弹"。
            ManifestStrings.rewriteActions(apkModule, oldPackage, newPackage);
            // ★ 兜底：按前缀替换所有旧包名 authority（支持分号分隔）
            ApkAuthorityResolver.replaceAuthorityByPrefix(apkModule, oldPackage, newPackage);

            sModifiedShizukuAuthority = newShizukuAuth;
            sModifiedFileProviderAuthority = newFileProviderAuth;

            Log.i(TAG, "✓ Shizuku authority -> " + newShizukuAuth);
            Log.i(TAG, "✓ FileProvider authority -> " + newFileProviderAuth);
            Log.i(TAG, "✓ Connector authority -> " + newConnectorAuth);
            Log.i(TAG, "✓ Startup authority -> " + newStartupAuth);

            // ========== DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION ==========
            String oldDynamicPerm = oldPackage + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION";
            String newDynamicPerm = newPackage + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION";
            ApkAuthorityResolver.modifyAttributeValue(
                    apkModule, AndroidManifest.ID_name, oldDynamicPerm, newDynamicPerm);
            Log.i(TAG, "✓ Dynamic权限名修改成功: " + oldDynamicPerm + " -> " + newDynamicPerm);

            // ========== 应用名 ==========
            // 从 APK 里读原来的应用名，别写死。
            String oldAppName = ApkAuthorityResolver.readAppName(apkModule);
            if (oldAppName == null || oldAppName.isEmpty()) {
                oldAppName = oldPackage;
            }
            String newAppName;
            if (customAppName != null && !customAppName.trim().isEmpty()) {
                newAppName = customAppName.trim();
            } else {
                newAppName = generateRandomAppName(oldAppName.length());
            }
            // 直接写字面量到 android:label。
            // 老实现走 modifyAppName 做字符串 replace，遇到 @string/app_name
            // 这种资源引用就静默不生效，桌面名不会跟着变。
            boolean nameOk = AppLabel.write(apkModule, newAppName);
            if (!nameOk) {
                // 兜底再用老路径试一次
                ApkAuthorityResolver.modifyAppName(apkModule, oldAppName, newAppName);
            }
            Log.i(TAG, "✓ 应用名修改" + (nameOk ? "成功" : "兜底") + ": " + oldAppName + " -> " + newAppName);

            // ========== 修改 res/xml/shortcuts.xml ==========
            callback.onProgress(50, "修改快捷方式包名...");
            modifyShortcutsTargetPackage(apkModule, oldPackage, newPackage);

            callback.onProgress(60, "设置文件存储方式...");
            apkModule.setExtractNativeLibs(false);
            apkModule.getUncompressedFiles().addPath("resources.arsc");

            callback.onProgress(75, "写入APK文件...");
            apkModule.writeApk(newApkFile);
            Log.i(TAG, "✓ APK写入成功");

            callback.onProgress(85, "APK修改完成");

            if (!newApkFile.exists() || newApkFile.length() == 0) {
                throw new IOException("生成的APK文件无效");
            }
            return newApkFile;

        } catch (Exception e) {
            Log.e(TAG, "APK修改失败: " + e.getMessage(), e);
            throw new IOException("APK修改失败: " + e.getMessage(), e);
        } finally {
            if (apkModule != null) {
                try { apkModule.close(); } catch (IOException ignored) {}
            }
        }
    }

    private static void modifyShortcutsTargetPackage(ApkModule apkModule, String oldPackage, String newPackage) {
        try {
            String path = "res/xml/shortcuts.xml";
            if (!apkModule.containsFile(path)) return;

            ResXmlDocument document = apkModule.getResXmlDocument(path);
            if (document == null) return;

            ResXmlElement root = document.getDocumentElement();
            boolean changed = updateResXmlElementRecursive(root, oldPackage, newPackage);

            if (changed) {
                document.refreshFull();
                BlockInputSource<ResXmlDocument> newSource = new BlockInputSource<>(path, document);
                apkModule.add(newSource);
                Log.i(TAG, "✓ shortcuts.xml targetPackage 修改成功: " + oldPackage + " -> " + newPackage);
            }
        } catch (Throwable t) {
            Log.e(TAG, "修改 shortcuts.xml 失败: " + t.getMessage(), t);
        }
    }

    private static boolean updateResXmlElementRecursive(ResXmlElement element, String oldPackage, String newPackage) {
        if (element == null) return false;
        boolean changed = false;

        if ("intent".equals(element.getName())) {
            java.util.Iterator<ResXmlAttribute> iterator = element.getAttributes();
            while (iterator != null && iterator.hasNext()) {
                ResXmlAttribute attr = iterator.next();
                if (attr.getName() != null && attr.getName().contains("targetPackage")
                        && oldPackage.equals(attr.getValueAsString())) {
                    attr.setValueAsString(newPackage);
                    changed = true;
                }
            }
        }

        java.util.Iterator<ResXmlElement> childIterator = element.getElements();
        while (childIterator != null && childIterator.hasNext()) {
            if (updateResXmlElementRecursive(childIterator.next(), oldPackage, newPackage)) {
                changed = true;
            }
        }
        return changed;
    }

    private static void deleteRecursive(File fileOrDirectory) {
        if (fileOrDirectory.isDirectory()) {
            File[] children = fileOrDirectory.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursive(child);
            }
        }
        fileOrDirectory.delete();
    }
}