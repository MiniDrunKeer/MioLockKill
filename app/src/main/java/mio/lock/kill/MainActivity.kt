package mio.lock.kill

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mio.lock.kill.ui.common.root.AppRoot
import mio.lock.kill.ui.common.onboarding.OnboardingPrefs
import mio.lock.kill.ui.common.onboarding.md3.Md3OnboardingScreen
import mio.lock.kill.ui.common.toast.MioToasterHost
import mio.lock.kill.ui.common.viewmodel.log.Log
import mio.lock.kill.ui.common.viewmodel.protect.ProtectViewModel
import mio.lock.kill.ui.common.viewmodel.protect.ProtectViewModelHolder
import java.lang.ref.WeakReference

class MainActivity : mio.lock.kill.BaseActivity() {

    companion object {
        private const val TAG = "MainActivity"
        private const val PREFS_NAME = "protection_prefs"
        private const val KEY_BUILTIN_WHITELIST = "builtin_whitelist"
        private const val KEY_USER_WHITELIST = "user_whitelist"
        private const val KEY_INITIALIZED = "whitelist_initialized"

        private const val REQ_NOTIFICATION = 1001

        /** 脚本静默唤醒用的 extra，值为 true 时启动后立刻退到后台 */
        const val EXTRA_SILENT_WAKE = "silent_wake"

        private var instanceRef: WeakReference<MainActivity>? = null

        fun getInstance(): MainActivity? = instanceRef?.get()
    }

    private lateinit var soundKeyListener: SoundKeyListener

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // 热启动也要处理静默唤醒（进程已在后台被拉起的场景）
        if (handleSilentWake()) return
        handleShortcutIntent(intent)
    }

    /**
     * 救援脚本的静默唤醒。
     *
     * 后台进程被系统冻住（cgroup freezer）后，脚本只有用 `am start`
     * 才能把它拉回可调度状态 —— 但又不想真的把界面怼到用户脸上。
     *
     * 所以脚本带 `silent=1` 启动本页，我们在这里立刻退到后台：
     *   moveTaskToBack 之后 Activity 不在前台，但进程仍然是可调度状态，
     *   无障碍服务继续工作，TYPE_ACCESSIBILITY_OVERLAY 照样能弹。
     *
     * 代价可以忽略：Activity 只创建/恢复一帧就被推回后台。
     */
    private fun handleSilentWake(): Boolean {
        val silent = intent?.getBooleanExtra(EXTRA_SILENT_WAKE, false) ?: false
        if (!silent) return false
        intent?.removeExtra(EXTRA_SILENT_WAKE)
        Log.i(TAG, "静默唤醒：不渲染界面，直接退到后台")

        // 窗口背景再压一层透明，防止主题没生效时闪一下白底
        runCatching {
            window?.setBackgroundDrawableResource(android.R.color.transparent)
        }

        // 等窗口真正挂上再退，否则 moveTaskToBack 可能不生效
        window?.decorView?.post {
            runCatching { moveTaskToBack(true) }
        }
        return true
    }

    /**
     * 处理桌面快捷方式带来的工具 id。
     *
     * 冷启动时写入 ToolRegistry.pendingToolId，由 AppRoot 启动时兜底读取；
     * 热启动（应用已在后台）时额外发一条本地广播，让 AppRoot 立即切到工具页。
     */
    private fun handleShortcutIntent(intent: Intent?) {
        val toolId = intent?.getStringExtra(
            mio.lock.kill.ui.md3.page.toolbox.ToolShortcutHelper.EXTRA_TOOL_ID
        ) ?: return
        Log.i(TAG, "快捷方式启动，工具 id=$toolId")
        intent.removeExtra(mio.lock.kill.ui.md3.page.toolbox.ToolShortcutHelper.EXTRA_TOOL_ID)
        mio.lock.kill.ui.md3.page.toolbox.ToolRegistry.pendingToolId = toolId
        try {
            LocalBroadcastManager.getInstance(this).sendBroadcast(
                Intent(mio.lock.kill.ui.common.root.ACTION_GOTO_TOOL).apply {
                    setPackage(packageName)
                    putExtra(mio.lock.kill.ui.common.root.EXTRA_TOOL_ID, toolId)
                }
            )
        } catch (t: Throwable) {
            Log.w(TAG, "发送快捷方式广播失败", t)
        }
    }

    private val fullProtectionResultReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val success = intent?.getBooleanExtra("success", false) ?: false
            val count = intent?.getIntExtra("count", 0) ?: 0
            ProtectViewModelHolder.onFullProtectionResult(success, count)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // ★ 必须在 super.onCreate 之前切主题，否则窗口已经用默认主题建好了
        //
        // 静默唤醒（救援脚本 am start --ez silent_wake true）时换成不可见主题：
        //   进程被 cgroup freezer 冻住时，只有 am start 能解冻，
        //   但我们不希望界面真的出现在用户眼前。
        //   透明 + 无动画 + 无预览图，再加上后面的 moveTaskToBack，
        //   用户视角就是「画面完全没变化」。
        val silentWake = intent?.getBooleanExtra(EXTRA_SILENT_WAKE, false) ?: false
        if (silentWake) {
            setTheme(R.style.Theme_MioLockKill_Invisible)
        }

        super.onCreate(savedInstanceState)
        Log.i(TAG, "MainActivity 启动, 包名: $packageName, silentWake=$silentWake")

        // 桌面快捷方式直达：带着工具 id 启动
        handleShortcutIntent(intent)

        requestNotificationPermissionIfNeeded()

        instanceRef = WeakReference(this)
        soundKeyListener = SoundKeyListener(this)
        initDefaultWhitelist()

        val action = "$packageName.FULL_PROTECTION_RESULT"
        LocalBroadcastManager.getInstance(this)
            .registerReceiver(fullProtectionResultReceiver, IntentFilter(action))

        // 静默唤醒：不建 Compose 树，省掉整屏渲染
        if (handleSilentWake()) {
            return
        }

        // 直接 setContent
        setContent {
            MioToasterHost {
                if (!OnboardingPrefs.isDone(this@MainActivity)) {
                    val onDone: () -> Unit = {
                        OnboardingPrefs.setDone(this@MainActivity)
                        recreate()
                    }
                    val ctx = this@MainActivity
                    val dark = androidx.compose.foundation.isSystemInDarkTheme()
                    val scheme = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        if (dark) androidx.compose.material3.dynamicDarkColorScheme(ctx)
                        else androidx.compose.material3.dynamicLightColorScheme(ctx)
                    } else {
                        if (dark) androidx.compose.material3.darkColorScheme()
                        else androidx.compose.material3.lightColorScheme()
                    }
                    androidx.compose.material3.MaterialTheme(colorScheme = scheme) {
                        Md3OnboardingScreen(onFinish = onDone)
                    }
                } else {
                    AppRoot(
                        soundKeyListener = soundKeyListener
                    )
                }
            }
        }

        // 异步创建 ViewModel + reconcile（移除 AutoProtectViewModel 的强行创建，交给 ProtectScreen）
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val protectVm = ViewModelProvider(this@MainActivity)[ProtectViewModel::class.java]
                ProtectViewModelHolder.setViewModel(protectVm)
                protectVm.reconcileProtectionState()

                Log.i(TAG, "已主动创建 ProtectViewModel 并触发恢复")
            } catch (e: Exception) {
                Log.e(TAG, "创建 ViewModel / 恢复失败: ${e.message}")
            }
        }
    }

    override fun onResume() {
        super.onResume()
        try {
            // 移除 AutoProtect 的 onResume 恢复
            ProtectViewModelHolder.getViewModel()?.reconcileProtectionState()
        } catch (e: Exception) {
            Log.e(TAG, "onResume 恢复失败: ${e.message}")
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQ_NOTIFICATION
                )
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    fun getSoundKeyListener(): SoundKeyListener = soundKeyListener

    private fun initDefaultWhitelist() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_INITIALIZED, false)) return

        val defaultWhitelist = setOf(
            "roro.stellar.manager", "com.hamondev.shevery",
            "moe.shizuku.privileged.api", "com.sukisu.ultra",
            "com.tencent.mobileqq", "mio.lock.kill",
            "com.tencent.tim", "bin.mt.plus",
            "com.wn.app.np", "com.tencent.mm"
        )

        prefs.edit()
            .putStringSet(KEY_BUILTIN_WHITELIST, defaultWhitelist)
            .putStringSet(KEY_USER_WHITELIST, emptySet())
            .putBoolean(KEY_INITIALIZED, true)
            .apply()
    }

    override fun onDestroy() {
        super.onDestroy()

        if (instanceRef?.get() == this) instanceRef = null
        try {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(fullProtectionResultReceiver)
        } catch (e: Exception) {}
    }
}