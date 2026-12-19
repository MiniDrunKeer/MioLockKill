package mio.lock.kill;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import androidx.core.app.NotificationCompat;

import mio.lock.kill.ui.common.viewmodel.log.AppLogger;

public class KeepAliveService extends Service {
    private static final String TAG = "KeepAliveService";
    private static final String PREFS_NAME = "lock_killer_settings";

    private static final String KEY_NOTIFICATION_KEEP_ALIVE = "notification_keep_alive";
    private static final String KEY_FLOATING_KEEP_ALIVE = "floating_keep_alive";

    private static final String ACTION_START_NOTIFICATION = "START_NOTIFICATION_KEEP_ALIVE";
    private static final String ACTION_STOP_NOTIFICATION = "STOP_NOTIFICATION_KEEP_ALIVE";
    private static final String ACTION_START_FLOATING = "START_FLOATING_KEEP_ALIVE";
    private static final String ACTION_STOP_FLOATING = "STOP_FLOATING_KEEP_ALIVE";

    private static final int NOTIFICATION_ID = 1001;
    private static final String CHANNEL_ID = "keep_alive_channel";

    private WindowManager windowManager;
    private View floatingView;
    private WindowManager.LayoutParams floatingParams;
    private Handler handler;
    private boolean isNotificationKeepAlive = false;
    private boolean isFloatingKeepAlive = false;

    @Override
    public void onCreate() {
        super.onCreate();
        AppLogger.INSTANCE.i(TAG, "========== 保活服务创建 ==========");

        handler = new Handler(Looper.getMainLooper());
        windowManager = (WindowManager) getSystemService(Context.WINDOW_SERVICE);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        isNotificationKeepAlive = prefs.getBoolean(KEY_NOTIFICATION_KEEP_ALIVE, false);
        isFloatingKeepAlive = prefs.getBoolean(KEY_FLOATING_KEEP_ALIVE, false);

        AppLogger.INSTANCE.i(TAG, "通知栏保活状态: " + isNotificationKeepAlive);
        AppLogger.INSTANCE.i(TAG, "悬浮窗保活状态: " + isFloatingKeepAlive);

        ensureForeground();
        if (isNotificationKeepAlive) {
            startNotificationKeepAlive();
        }

        if (isFloatingKeepAlive && checkFloatingPermission()) {
            startFloatingKeepAlive();
        } else if (isFloatingKeepAlive && !checkFloatingPermission()) {
            prefs.edit().putBoolean(KEY_FLOATING_KEEP_ALIVE, false).apply();
            isFloatingKeepAlive = false;
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        AppLogger.INSTANCE.i(TAG, "保活服务收到命令, action=" + (intent != null ? intent.getAction() : "null"));

        if (intent != null && intent.getAction() != null) {
            String action = intent.getAction();
            switch (action) {
                case ACTION_START_NOTIFICATION:
                    startNotificationKeepAlive();
                    break;
                case ACTION_STOP_NOTIFICATION:
                    stopNotificationKeepAlive();
                    break;
                case ACTION_START_FLOATING:
                    startFloatingKeepAlive();
                    break;
                case ACTION_STOP_FLOATING:
                    stopFloatingKeepAlive();
                    break;
            }
        }

        if (!isNotificationKeepAlive && !isFloatingKeepAlive) {
            AppLogger.INSTANCE.i(TAG, "所有保活已关闭，停止服务");
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    /**
     * ★ 划掉最近任务卡片时触发，尝试 1 秒后重启自己
     */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        AppLogger.INSTANCE.i(TAG, "★ onTaskRemoved 被调用");

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean notif = prefs.getBoolean(KEY_NOTIFICATION_KEEP_ALIVE, false);
        boolean floating = prefs.getBoolean(KEY_FLOATING_KEEP_ALIVE, false);

        AppLogger.INSTANCE.i(TAG, "  notif=" + notif + ", floating=" + floating);

        if (notif || floating) {
            try {
                Intent restartIntent = new Intent(getApplicationContext(), KeepAliveService.class);
                PendingIntent pi = PendingIntent.getService(
                    this, 1, restartIntent,
                    PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE
                );
                AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
                if (am != null) {
                    am.set(
                        AlarmManager.ELAPSED_REALTIME,
                        SystemClock.elapsedRealtime() + 1000,
                        pi
                    );
                    AppLogger.INSTANCE.i(TAG, "  ✓ 已设置 1s 后重启");
                }
            } catch (Exception e) {
                AppLogger.INSTANCE.e(TAG, "  ✗ 设置重启失败: " + e.getMessage());
            }
        } else {
            AppLogger.INSTANCE.i(TAG, "  开关都关了，不重启");
        }

        super.onTaskRemoved(rootIntent);
    }


    /**
     * ★ 兜底：只要服务是被 startForegroundService() 拉起来的，
     * 就一定要在超时前调用 startForeground()，否则系统会抛
     * ForegroundServiceDidNotStartInTimeException 并整个进程崩溃。
     *
     * 原来的实现只在 `isNotificationKeepAlive == true` 时才 startForeground，
     * 于是 shell 通过 startForegroundService 拉起、但 prefs 里还没开
     * 「通知栏保活」的情况下，onCreate 里一次都没调 startForeground →
     * 几秒后直接崩（日志：... KeepAliveService c:com.android.shell）。
     *
     * 这里改成：无论如何先占住前台（用一个轻量通知），
     * 真实逻辑（要不要保留通知）由 onStartCommand 里的 switch 决定。
     */
    private void ensureForeground() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "核心保护服务",
                    NotificationManager.IMPORTANCE_LOW
                );
                channel.setDescription("保持应用在后台持续运行");
                channel.setShowBadge(false);
                channel.enableVibration(false);
                channel.setSound(null, null);
                NotificationManager manager = getSystemService(NotificationManager.class);
                if (manager != null) {
                    manager.createNotificationChannel(channel);
                }
            }

            Intent notificationIntent = new Intent(this, MainActivity.class);
            PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                notificationIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            String appLabel;
            try {
                appLabel = getPackageManager()
                    .getApplicationLabel(getPackageManager().getApplicationInfo(getPackageName(), 0))
                    .toString();
            } catch (Exception e) {
                appLabel = "澪御";
            }

            Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(appLabel)
                .setContentText("正在保护您的设备安全")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .setAutoCancel(false)
                .build();

            startForeground(NOTIFICATION_ID, notification);
        } catch (Exception e) {
            AppLogger.INSTANCE.e(TAG, "ensureForeground 失败: " + e.getMessage());
        }
    }
    private void startNotificationKeepAlive() {
        AppLogger.INSTANCE.i(TAG, "启动通知栏保活");

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "核心保护服务",
                    NotificationManager.IMPORTANCE_LOW
                );
                channel.setDescription("保持应用在后台持续运行");
                channel.setShowBadge(false);
                channel.enableVibration(false);
                channel.setSound(null, null);

                NotificationManager manager = getSystemService(NotificationManager.class);
                if (manager != null) {
                    manager.createNotificationChannel(channel);
                }
            }

            Intent notificationIntent = new Intent(this, MainActivity.class);
            PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                notificationIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            // ★ 动态 App 名
            String appLabel;
            try {
                appLabel = getPackageManager()
                    .getApplicationLabel(getPackageManager().getApplicationInfo(getPackageName(), 0))
                    .toString();
            } catch (Exception e) {
                appLabel = "澪御";
            }

            Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(appLabel)
                .setContentText("正在保护您的设备安全")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .setAutoCancel(false)
                .build();

            startForeground(NOTIFICATION_ID, notification);
            isNotificationKeepAlive = true;

            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.edit().putBoolean(KEY_NOTIFICATION_KEEP_ALIVE, true).apply();

            AppLogger.INSTANCE.i(TAG, "通知栏保活已启动");
        } catch (Exception e) {
            AppLogger.INSTANCE.e(TAG, "启动通知栏保活失败: " + e.getMessage());
        }
    }

    private void stopNotificationKeepAlive() {
        AppLogger.INSTANCE.i(TAG, "停止通知栏保活");

        try {
            isNotificationKeepAlive = false;

            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.edit().putBoolean(KEY_NOTIFICATION_KEEP_ALIVE, false).apply();

            if (isFloatingKeepAlive) {
                stopForeground(true);
                AppLogger.INSTANCE.i(TAG, "通知栏保活已停止，保留悬浮窗保活");
            } else {
                stopForeground(true);
                AppLogger.INSTANCE.i(TAG, "通知栏保活已停止");
            }
        } catch (Exception e) {
            AppLogger.INSTANCE.e(TAG, "停止通知栏保活失败: " + e.getMessage());
        }
    }

    private void startFloatingKeepAlive() {
        AppLogger.INSTANCE.i(TAG, "启动悬浮窗保活");

        if (!checkFloatingPermission()) {
            AppLogger.INSTANCE.w(TAG, "没有悬浮窗权限，无法启动");
            return;
        }

        try {
            if (floatingView != null && windowManager != null) {
                try {
                    windowManager.removeView(floatingView);
                } catch (Exception ignored) {
                }
                floatingView = null;
            }

            floatingView = new View(this);
            floatingView.setBackgroundColor(Color.TRANSPARENT);

            floatingParams = new WindowManager.LayoutParams(
                1, 1,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            );

            floatingParams.gravity = Gravity.TOP | Gravity.START;
            floatingParams.x = 0;
            floatingParams.y = 0;

            windowManager.addView(floatingView, floatingParams);
            isFloatingKeepAlive = true;

            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.edit().putBoolean(KEY_FLOATING_KEEP_ALIVE, true).apply();

            AppLogger.INSTANCE.i(TAG, "悬浮窗保活已启动");
        } catch (Exception e) {
            AppLogger.INSTANCE.e(TAG, "启动悬浮窗保活失败: " + e.getMessage());
            isFloatingKeepAlive = false;

            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.edit().putBoolean(KEY_FLOATING_KEEP_ALIVE, false).apply();
        }
    }

    private void stopFloatingKeepAlive() {
        AppLogger.INSTANCE.i(TAG, "停止悬浮窗保活");

        try {
            if (floatingView != null && windowManager != null) {
                try {
                    windowManager.removeView(floatingView);
                    AppLogger.INSTANCE.i(TAG, "悬浮窗已移除");
                } catch (Exception e) {
                    AppLogger.INSTANCE.w(TAG, "移除悬浮窗失败: " + e.getMessage());
                }
                floatingView = null;
            }

            isFloatingKeepAlive = false;

            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.edit().putBoolean(KEY_FLOATING_KEEP_ALIVE, false).apply();

            AppLogger.INSTANCE.i(TAG, "悬浮窗保活已停止");
        } catch (Exception e) {
            AppLogger.INSTANCE.e(TAG, "停止悬浮窗保活失败: " + e.getMessage());
        }
    }

    private boolean checkFloatingPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Settings.canDrawOverlays(this);
        }
        return true;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        AppLogger.INSTANCE.i(TAG, "========== 保活服务销毁 ==========");

        if (floatingView != null && windowManager != null) {
            try {
                windowManager.removeView(floatingView);
                AppLogger.INSTANCE.i(TAG, "悬浮窗已清理");
            } catch (Exception ignored) {
            }
            floatingView = null;
        }

        if (handler != null) {
            handler.removeCallbacksAndMessages(null);
        }

        AppLogger.INSTANCE.i(TAG, "保活服务资源已清理");
    }
}