package mio.lock.kill.randomizer;

import android.util.Log;

import com.reandroid.apk.ApkModule;
import com.reandroid.app.AndroidManifest;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlElement;

import java.util.Iterator;

/**
 * APK 清单修改器。
 */
public class ApkAuthorityResolver {

    private static final String TAG = "ApkAuthorityResolver";

    /**
     * 按后缀匹配并替换 authority。
     */
    public static void replaceAuthorityBySuffix(ApkModule apkModule, String suffix, String newAuthority) {
        try {
            AndroidManifestBlock manifestBlock = apkModule.getAndroidManifest();
            if (manifestBlock == null) return;
            replaceAuthorityBySuffixInElement(manifestBlock.getDocumentElement(), suffix, newAuthority);
        } catch (Exception e) {
            Log.e(TAG, "替换authority失败: " + e.getMessage());
        }
    }

    private static void replaceAuthorityBySuffixInElement(ResXmlElement element, String suffix, String newAuthority) {
        if (element == null) return;

        ResXmlAttribute authorityAttr = element.searchAttributeByResourceId(AndroidManifest.ID_authorities);
        if (authorityAttr != null) {
            String value = authorityAttr.getValueAsString();
            if (value != null && value.endsWith(suffix)) {
                authorityAttr.setValueAsString(newAuthority);
                Log.i(TAG, "authority: " + value + " -> " + newAuthority);
            }
        }

        Iterator<ResXmlElement> iterator = element.getElements();
        while (iterator.hasNext()) {
            replaceAuthorityBySuffixInElement(iterator.next(), suffix, newAuthority);
        }
    }

    /**
     * 修改属性值，用于 DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION 等。
     */
    public static void modifyAttributeValue(ApkModule apkModule, int attrId,
                                            String oldValue, String newValue) {
        try {
            AndroidManifestBlock manifestBlock = apkModule.getAndroidManifest();
            if (manifestBlock == null) return;
            modifyAttributeValueInElement(manifestBlock.getDocumentElement(), attrId, oldValue, newValue);
        } catch (Exception e) {
            Log.e(TAG, "修改属性值失败: " + e.getMessage());
        }
    }

    private static void modifyAttributeValueInElement(ResXmlElement element, int attrId,
                                                      String oldValue, String newValue) {
        if (element == null) return;
        ResXmlAttribute attr = element.searchAttributeByResourceId(attrId);
        if (attr != null) {
            String value = attr.getValueAsString();
            if (value != null && value.equals(oldValue)) {
                attr.setValueAsString(newValue);
                Log.i(TAG, "属性值: " + oldValue + " -> " + newValue);
            }
        }
        Iterator<ResXmlElement> iterator = element.getElements();
        while (iterator.hasNext()) {
            modifyAttributeValueInElement(iterator.next(), attrId, oldValue, newValue);
        }
    }

    // 读 manifest 里 application 的 label，拿不到就返回 null。
    public static String readAppName(ApkModule apkModule) {
        try {
            AndroidManifestBlock manifestBlock = apkModule.getAndroidManifest();
            if (manifestBlock == null) return null;
            String label = manifestBlock.getApplicationLabelString();
            if (label != null && !label.isEmpty()) return label;
            ResXmlElement applicationElement = manifestBlock.getApplicationElement();
            if (applicationElement != null) {
                ResXmlAttribute labelAttr = applicationElement.searchAttributeByResourceId(AndroidManifest.ID_label);
                if (labelAttr != null) return labelAttr.getValueAsString();
            }
        } catch (Exception e) {
            Log.e(TAG, "读取应用名失败: " + e.getMessage());
        }
        return null;
    }

    public static void modifyAppName(ApkModule apkModule, String oldName, String newName) {
        try {
            AndroidManifestBlock manifestBlock = apkModule.getAndroidManifest();
            if (manifestBlock == null) return;
            ResXmlElement applicationElement = manifestBlock.getApplicationElement();
            if (applicationElement != null) {
                ResXmlAttribute labelAttr = applicationElement.searchAttributeByResourceId(AndroidManifest.ID_label);
                if (labelAttr != null) {
                    String value = labelAttr.getValueAsString();
                    if (value != null && value.contains(oldName)) {
                        labelAttr.setValueAsString(value.replace(oldName, newName));
                        Log.i(TAG, "应用名: " + oldName + " -> " + newName);
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "修改应用名失败: " + e.getMessage());
        }
    }

    public static void replaceAuthorityByPrefix(ApkModule apkModule, String oldPackage, String newPackage) {
        try {
            AndroidManifestBlock manifestBlock = apkModule.getAndroidManifest();
            if (manifestBlock == null) return;
            replaceAuthorityByPrefixInElement(manifestBlock.getDocumentElement(), oldPackage, newPackage);
        } catch (Exception e) {
            Log.e(TAG, "替换authority(前缀)失败: " + e.getMessage());
        }
    }

    private static void replaceAuthorityByPrefixInElement(ResXmlElement element, String oldPackage, String newPackage) {
        if (element == null) return;
        ResXmlAttribute authorityAttr = element.searchAttributeByResourceId(AndroidManifest.ID_authorities);
        if (authorityAttr != null) {
            String value = authorityAttr.getValueAsString();
            if (value != null && value.contains(oldPackage)) {
                String[] parts = value.split(";");
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < parts.length; i++) {
                    if (i > 0) sb.append(";");
                    String part = parts[i].trim();
                    if (part.startsWith(oldPackage)) {
                        sb.append(newPackage).append(part.substring(oldPackage.length()));
                    } else {
                        sb.append(part);
                    }
                }
                String newValue = sb.toString();
                if (!newValue.equals(value)) {
                    authorityAttr.setValueAsString(newValue);
                    Log.i(TAG, "authority: " + value + " -> " + newValue);
                }
            }
        }
        Iterator<ResXmlElement> iterator = element.getElements();
        while (iterator.hasNext()) {
            replaceAuthorityByPrefixInElement(iterator.next(), oldPackage, newPackage);
        }
    }

    public static void replacePackageTag(ApkModule apkModule, String oldPackage, String newPackage) {
        try {
            AndroidManifestBlock manifestBlock = apkModule.getAndroidManifest();
            if (manifestBlock == null) return;
            replacePackageTagInElement(manifestBlock.getDocumentElement(), oldPackage, newPackage);
        } catch (Exception e) {
            Log.e(TAG, "替换 package 标签失败: " + e.getMessage());
        }
    }

    private static void replacePackageTagInElement(ResXmlElement element, String oldPackage, String newPackage) {
        if (element == null) return;
        if ("package".equals(element.getName())) {
            ResXmlAttribute nameAttr = element.searchAttributeByResourceId(AndroidManifest.ID_name);
            if (nameAttr != null) {
                String value = nameAttr.getValueAsString();
                if (value != null && value.equals(oldPackage)) {
                    nameAttr.setValueAsString(newPackage);
                    Log.i(TAG, "package 标签: " + oldPackage + " -> " + newPackage);
                }
            }
        }
        Iterator<ResXmlElement> iterator = element.getElements();
        while (iterator.hasNext()) {
            replacePackageTagInElement(iterator.next(), oldPackage, newPackage);
        }
    }

    /**
     * 核心修复：因为没改 DEX，所有相对路径的组件名（如 .MyReceiver）
     * 如果包名变了，系统会找不到类，报 ClassNotFoundException 崩溃。
     * 这里将所有相对路径替换为原来的绝对路径。
     */
    public static void fixManifestComponentNames(ApkModule apkModule, String oldPackage, String newPackage) {
        try {
            AndroidManifestBlock manifestBlock = apkModule.getAndroidManifest();
            if (manifestBlock == null) return;
            // 关键：展开相对类名时必须用 newPackage。
            // 此时 <package> 已经是新包名了，如果还按 oldPackage 展开成
            // "mio.lock.zhi.ZhiAccessibilityService"，
            // 系统会按新包名去找这个类 → ClassNotFoundException，
            // 无障碍服务永远绑不上（表现：脚本跑了但密码窗不弹）。
            fixComponentRecursive(manifestBlock.getDocumentElement(), oldPackage, newPackage);
        } catch (Exception e) {
            Log.e(TAG, "修复 Manifest 组件绝对路径失败: " + e.getMessage());
        }
    }

    private static void fixComponentRecursive(ResXmlElement element, String oldPackage, String newPackage) {
        if (element == null) return;

        // 需要处理的属性 ID：android:name, android:targetActivity 等
        int[] attrIds = new int[]{
                AndroidManifest.ID_name,
                AndroidManifest.ID_targetActivity
        };

        for (int attrId : attrIds) {
            ResXmlAttribute attr = element.searchAttributeByResourceId(attrId);
            if (attr != null) {
                String value = attr.getValueAsString();
                if (value != null) {
                    // 如果是以 "." 开头的相对路径
                    if (value.startsWith(".")) {
                        // 相对名要按 **dex 里的真实包名**（旧包名）展开，
                        // 不能用 newPackage —— 那会指向不存在的类。
                        attr.setValueAsString(oldPackage + value);
                        Log.i(TAG, "展开相对类名: " + value + " -> " + oldPackage + value);
                    }
                    // 如果没有点，且首字母大写（比如 "MyReceiver"）
                    else if (!value.contains(".") && value.length() > 0 && Character.isUpperCase(value.charAt(0))) {
                        attr.setValueAsString(oldPackage + "." + value);
                        Log.i(TAG, "展开无包名类名: " + value + " -> " + oldPackage + "." + value);
                    }
                    // 注意：完全限定名（mio.lock.zhi.ZhiApp）绝对不能改！
                    // dex 里的类名是编译期定死的，改 manifest 的 android:name
                    // 只会让系统找不到类，直接 ClassNotFoundException。
                    // <package> 改了以后，android:name 仍写旧前缀是完全合法的。
                }
            }
        }

        Iterator<ResXmlElement> iterator = element.getElements();
        while (iterator.hasNext()) {
            fixComponentRecursive(iterator.next(), oldPackage, newPackage);
        }
    }
}