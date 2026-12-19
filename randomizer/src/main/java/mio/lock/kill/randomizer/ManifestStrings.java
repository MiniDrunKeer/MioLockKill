package mio.lock.kill.randomizer;

import android.util.Log;

import com.reandroid.apk.ApkModule;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlElement;

import java.util.Iterator;

/**
 * 把 manifest 里"以旧包名开头的字符串"统一换成新包名。
 *
 * 为什么必须做：
 *   改包名后，Application 的 android:name / Activity / Service 的类名
 *   如果还留着 mio.lock.zhi.xxx，系统会按新包名去找类，
 *   结果 ClassNotFoundException，无障碍服务直接起不来。
 *
 *   同时自定义的广播 action（mio.lock.zhi.action.ASK_PASSWORD）
 *   也是用旧包名拼的，脚本发的却是 ${新包名}.action.ASK_PASSWORD，
 *   两边对不上 → 广播 result=0，密码窗弹不出来。
 *
 * 这里只改 manifest 的**属性值**，不碰 Java 类名本身：
 *   类名换成了新包名前缀，但由于 Java 包名没变，
 *   系统仍然必须能找到那个类 —— 所以 R8/编译时不能改结构，
 *   这也是为什么本项目的 dex 里保留的是原包名（mio.lock.zhi 前缀）。
 *
 * 权衡：如果只改包名而不改类名前缀，Android 是允许的
 * （<package> 与 <application android:name> 不必同前缀）。
 * 但无障碍服务的 component 名会被脚本拼成新包名/旧类名，
 * 那样系统找不到。所以这里**只改 action 字符串**，
 * 类名保持原样，由脚本侧按"新包名 + 旧类名"来拼。
 */
public final class ManifestStrings {

    private static final String TAG = "ManifestStrings";

    private ManifestStrings() {}

    /**
     * 把所有 android:name/action 里以 oldPackage 开头的字符串换成 newPackage。
     *
     * 只处理 intent-filter 里的 <action>，以及自锁机制的 action 常量。
     * 组件类名（.ZhiActivity 等）不动 —— 见类注释。
     */
    public static boolean rewriteActions(ApkModule apkModule, String oldPackage, String newPackage) {
        try {
            AndroidManifestBlock manifest = apkModule.getAndroidManifest();
            if (manifest == null) return false;
            return walk(manifest.getDocumentElement(), oldPackage, newPackage);
        } catch (Throwable t) {
            Log.e(TAG, "改写 action 失败: " + t.getMessage(), t);
            return false;
        }
    }

    /** 递归遍历，只动 <action> 标签上的 android:name */
    private static boolean walk(ResXmlElement element, String oldPkg, String newPkg) {
        if (element == null) return false;
        boolean changed = false;
        try {
            // 只处理 action 标签
            if ("action".equals(element.getName())) {
                Iterator<ResXmlAttribute> attrs = element.getAttributes();
                while (attrs != null && attrs.hasNext()) {
                    ResXmlAttribute attr = attrs.next();
                    String value = attr.getValueAsString();
                    if (value != null && value.startsWith(oldPkg + ".")) {
                        String replaced = newPkg + value.substring(oldPkg.length());
                        attr.setValueAsString(replaced);
                        changed = true;
                        Log.i(TAG, "action: " + value + " -> " + replaced);
                    }
                }
            }

            Iterator<ResXmlElement> children = element.getElements();
            while (children != null && children.hasNext()) {
                changed |= walk(children.next(), oldPkg, newPkg);
            }

            if (changed) element.refresh();
        } catch (Throwable t) {
            Log.w(TAG, "遍历 manifest 失败: " + t.getMessage());
        }
        return changed;
    }
}
