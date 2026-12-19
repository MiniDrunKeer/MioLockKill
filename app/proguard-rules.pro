# ============================================================
# 澪御 (MioLockKill) ProGuard 规则
# ============================================================
-dontobfuscate
# ===== 保留本 App 全部代码 =====
-keep class mio.lock.kill.** { *; }
-keep interface mio.lock.kill.** { *; }
-keep enum mio.lock.kill.** { *; }
-keepnames class mio.lock.kill.** { *; }

-keepclassmembers class mio.lock.kill.** {
    <init>(...);
}

# ============================================================
# Shizuku 相关
# ============================================================
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-keep class dev.rikka.** { *; }
-keep class rikka.hidden.** { *; }

-keepclassmembers class * {
    @rikka.shizuku.* *;
    public static *** newProcess(...);
    public *** newProcess(...);
}

-keepclassmembers class * {
    companion object;
    <init>(...);
}
# 系统隐藏 API，R8 找不到但运行时存在
-dontwarn android.content.IIntentReceiver
# ★ Shizuku 引用大量 Android hidden API，R8 找不到这些类要 -dontwarn
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**
-dontwarn rikka.hidden.**
-dontwarn dev.rikka.**

# ===== Android hidden API（Shizuku 用反射调用）=====
-dontwarn android.app.ActivityManagerNative
-dontwarn android.app.ActivityThread
-dontwarn android.app.ContentProviderHolder
-dontwarn android.app.ContextImpl
-dontwarn android.app.IActivityManager
-dontwarn android.app.IActivityManager$**
-dontwarn android.app.IApplicationThread
-dontwarn android.app.IProcessObserver
-dontwarn android.app.IProcessObserver$**
-dontwarn android.app.IUidObserver
-dontwarn android.app.IUidObserver$**
-dontwarn android.app.ProfilerInfo
-dontwarn android.content.IContentProvider
-dontwarn android.content.pm.ILauncherApps
-dontwarn android.content.pm.IPackageManager
-dontwarn android.content.pm.ParceledListSlice
-dontwarn android.content.pm.UserInfo
-dontwarn android.ddm.DdmHandleAppName
-dontwarn android.hardware.display.IDisplayManager
-dontwarn android.os.IBatteryPropertiesRegistrar
-dontwarn android.os.IDeviceIdleController
-dontwarn android.os.IUserManager
-dontwarn android.os.SELinux
-dontwarn android.os.ServiceManager
-dontwarn android.os.SystemProperties
-dontwarn android.permission.IPermissionManager
-dontwarn android.view.IWindowManager
-dontwarn com.android.internal.app.IAppOpsService

# ============================================================
# androidx / kotlin / compose
# ============================================================
-keep class androidx.core.content.FileProvider { *; }
-keep class android.support.v4.content.FileProvider { *; }

-dontwarn androidx.**
-dontwarn kotlin.**
-dontwarn kotlinx.**
-dontwarn org.jetbrains.**

# ============================================================
# Compose
# ============================================================
-dontwarn androidx.compose.**

# ============================================================
# 反射 / 序列化
# ============================================================
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes InnerClasses
-keepattributes EnclosingMethod
-keepattributes SourceFile,LineNumberTable

# 保留 Parcelable
-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

# 保留 Serializable
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

-keep class moe.shizuku.manager.ShizukuApplication {
    public void onCreate();
}

# ============================================================
# Conscrypt（TLS / exportKeyingMaterial 必需，不能混淆）
# ============================================================
-keep class org.conscrypt.** { *; }
-keep interface org.conscrypt.** { *; }
-keepclassmembers class org.conscrypt.** { *; }
-dontwarn org.conscrypt.**

# Conscrypt 通过 JNI 调用的 native 方法不能混淆
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# TLS / SSL 相关（exportKeyingMaterial 所在）
-keep class android.net.ssl.** { *; }
-keep class javax.net.ssl.** { *; }
-dontwarn javax.net.ssl.**
-dontwarn android.net.ssl.**

# ============================================================
# 如果 roro 目录是独立包名，也要保留
# ============================================================
-keep class roro.** { *; }
-keep class com.roro.** { *; }