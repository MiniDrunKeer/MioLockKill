package mio.lock.kill;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.work.Configuration;
import org.lsposed.hiddenapibypass.HiddenApiBypass;
import mio.lock.kill.core.shell.StellarAuth;
import mio.lock.kill.ui.md3.page.toolbox.ToolRegistry;

public class MyApplication extends android.app.Application implements Configuration.Provider {

    private static final String TAG = "MyApplication";
    public static MyApplication instance;

    @NonNull
    @Override
    public Configuration getWorkManagerConfiguration() {
        return new Configuration.Builder().setMinimumLoggingLevel(Log.VERBOSE).build();
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        try {
            HiddenApiBypass.setHiddenApiExemptions("L");
            StellarAuth.INSTANCE.init(this);
        } catch (Throwable t) {
            Log.e(TAG, "初始化失败", t);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        
        mio.lock.kill.ui.ThemeManager.INSTANCE.init(this);
try {
    mio.lock.kill.KoinInitializer.INSTANCE.init(this);
} catch (Throwable t) {
    Log.e(TAG, "Koin 初始化失败", t);
}
        try {
            mio.lock.kill.core.protect.ProtectQuarantine.INSTANCE.sync(this);
        } catch (Throwable t) {
            Log.e(TAG, "隔离区 daemon 启动失败", t);
        }

        try {
            ToolRegistry.INSTANCE.initDefaultTools();
        } catch (Throwable t) {
            Log.e(TAG, "工具箱初始化失败", t);
        }

        try {
            mio.lock.kill.ui.md3.page.toolbox.ToolboxPrefs.INSTANCE.init(this);
        } catch (Throwable t) {
            Log.e(TAG, "工具箱偏好初始化失败", t);
        }

        try {
            mio.lock.kill.ui.AppIconManager.INSTANCE.init(this);
        } catch (Throwable t) {
            Log.e(TAG, "应用图标状态初始化失败", t);
        }
    }
}