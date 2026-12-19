package mio.lock.kill.admin;

import android.app.admin.DeviceAdminReceiver;

/**
 * 本应用自有的设备管理员组件。
 *
 * <p>替代原先散落在 {@code com.rosan.dhizuku.server.DhizukuDAReceiver} 里的设备管理员入口。
 * 这里只声明一个标准的 {@link DeviceAdminReceiver}，不实现任何 Dhizuku 私有接口：
 * 设备管理员的能力（{@code setApplicationHidden}、{@code setCameraDisabled} 等）
 * 全部由系统 {@code DevicePolicyManager} 提供，与第三方框架无关。
 *
 * <p>Manifest 中需要同步声明：
 * <pre>
 *   &lt;receiver android:name="mio.lock.kill.admin.DaReceiver"
 *             android:permission="android.permission.BIND_DEVICE_ADMIN"
 *             android:exported="true"&gt;
 *       &lt;meta-data android:name="android.app.device_admin"
 *                  android:resource="@xml/device_admin_receiver" /&gt;
 *       &lt;intent-filter&gt;
 *           &lt;action android:name="android.app.action.DEVICE_ADMIN_ENABLED" /&gt;
 *       &lt;/intent-filter&gt;
 *   &lt;/receiver&gt;
 * </pre>
 */
public class DaReceiver extends DeviceAdminReceiver {
}
