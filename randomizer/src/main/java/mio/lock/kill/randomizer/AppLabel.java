package mio.lock.kill.randomizer;

import android.util.Log;

import com.reandroid.apk.ApkModule;
import com.reandroid.app.AndroidManifest;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ResConfig;
import com.reandroid.arsc.value.ValueItem;

import java.util.ArrayList;
import java.util.List;

/**
 * 应用名（桌面显示名 / 无障碍服务名 / 应用标题）的统一替换。
 *
 * 为什么之前"改完桌面名字没变"：
 *   1. android:label 大多是 @string/app_name 资源引用，
 *      对它做 setValueAsString 只是把引用换成字面量，
 *      但 **桌面图标名取的是 Activity 的 label**，
 *      无障碍服务名取的是 **Service 的 label**，
 *      只改 application 那一个，这两处都不动 —— 看起来就像"没改"。
 *   2. 资源表里 @string/app_name 的值还是旧的，
 *      部分 ROM 的包管理器会优先读资源，于是又回到旧名字。
 *
 * 所以正确做法是两件事一起做：
 *   A. 把资源表里 app_name 的所有语言条目都改成新名字
 *   B. 把 manifest 里 application / activity / service 等
 *      所有 android:label 一律写成新名字字面量
 */
public final class AppLabel {

    private static final String TAG = "AppLabel";

    /** 优先修改的字符串资源名 */
    private static final String[] NAME_RESOURCES = {
            "app_name", "application_name", "app_label"
    };

    private AppLabel() {}

    /** 读当前应用名；读到资源引用时返回 null */
    public static String read(ApkModule apkModule) {
        try {
            AndroidManifestBlock block = apkModule.getAndroidManifest();
            if (block == null) return null;
            String label = block.getApplicationLabelString();
            if (label != null && !label.isEmpty() && !label.startsWith("@")) return label;
        } catch (Throwable t) {
            Log.w(TAG, "读取应用名失败: " + t.getMessage());
        }
        return null;
    }

    /**
     * 统一改名字。
     *
     * @return true 表示至少成功改到一处
     */
    public static boolean write(ApkModule apkModule, String newName) {
        if (newName == null || newName.trim().isEmpty()) return false;

        boolean resOk = renameStringResources(apkModule, newName);
        boolean manifestOk = renameAllManifestLabels(apkModule, newName);

        Log.i(TAG, "应用名 -> " + newName + " (资源=" + resOk + ", manifest=" + manifestOk + ")");
        return resOk || manifestOk;
    }

    // ============================================================
    // A. 改资源表里的 app_name（含所有语言配置）
    // ============================================================

    private static boolean renameStringResources(ApkModule apkModule, String newName) {
        boolean changed = false;
        try {
            TableBlock table = apkModule.getTableBlock();
            if (table == null) return false;

            for (String resName : NAME_RESOURCES) {
                List<Entry> entries = new ArrayList<>();
                try {
                    // 签名：getEntries(type, name, config)，config 传 null 取全部配置
                    java.util.Iterator<Entry> it = table.getEntries("string", resName, null);
                    while (it != null && it.hasNext()) {
                        Entry e = it.next();
                        if (e != null) entries.add(e);
                    }
                } catch (Throwable ignored) {
                    // 某个资源名不存在就算了
                }

                for (Entry entry : entries) {
                    try {
                        // 跳过非字符串资源
                        entry.setValueAsString(newName);
                        changed = true;
                        Log.i(TAG, "资源 " + resName + " -> " + newName);
                    } catch (Throwable t) {
                        Log.w(TAG, "改资源 " + resName + " 失败: " + t.getMessage());
                    }
                }
            }

            if (changed) {
                table.refresh();
                apkModule.getUncompressedFiles().addPath("resources.arsc");
            }
        } catch (Throwable t) {
            Log.e(TAG, "改字符串资源失败: " + t.getMessage(), t);
        }
        return changed;
    }

    // ============================================================
    // B. 把 manifest 里所有 android:label 都写成字面量
    // ============================================================

    private static boolean renameAllManifestLabels(ApkModule apkModule, String newName) {
        boolean changed = false;
        try {
            AndroidManifestBlock block = apkModule.getAndroidManifest();
            if (block == null) return false;

            // application 必须改（没有就补）
            ResXmlElement application = block.getApplicationElement();
            if (application != null) {
                ResXmlAttribute label = application.searchAttributeByResourceId(AndroidManifest.ID_label);
                if (label == null) {
                    label = application.getOrCreateAndroidAttribute("label", AndroidManifest.ID_label);
                }
                if (label != null) {
                    label.setValueAsString(newName);
                    changed = true;
                }
                // 递归处理 application 下所有子元素（activity / service / receiver / provider / alias）
                changed |= walk(application, newName);
            }

            if (changed) {
                // 改完必须刷新，否则写出去还是旧 chunk
                block.refresh();
            }
        } catch (Throwable t) {
            Log.e(TAG, "改 manifest label 失败: " + t.getMessage(), t);
        }
        return changed;
    }

    /** 递归找 android:label 并写字面量 */
    private static boolean walk(ResXmlElement element, String newName) {
        boolean changed = false;
        if (element == null) return false;
        try {
            ResXmlAttribute label = element.searchAttributeByResourceId(AndroidManifest.ID_label);
            if (label != null) {
                label.setValueAsString(newName);
                changed = true;
            }
            // ResXmlElement 没有按索引取子节点的方法，
            // 用 getElements() 拿到全部子元素迭代器
            java.util.Iterator<ResXmlElement> it = element.getElements();
            while (it != null && it.hasNext()) {
                changed |= walk(it.next(), newName);
            }
        } catch (Throwable t) {
            Log.w(TAG, "遍历 manifest 节点失败: " + t.getMessage());
        }
        return changed;
    }
}
