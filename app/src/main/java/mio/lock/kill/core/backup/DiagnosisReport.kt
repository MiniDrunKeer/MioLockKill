package mio.lock.kill.core.backup

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.Settings
import mio.lock.kill.BuildConfig
import mio.lock.kill.MyAccessibilityService
import mio.lock.kill.core.auth.AuthModeManager
import mio.lock.kill.core.aianalyze.provider.AiProviderStore
import mio.lock.kill.ui.common.viewmodel.log.AppLogger
import mio.lock.kill.ui.common.viewmodel.setting.TriggerConfigStore
import mio.lock.kill.ui.common.viewmodel.protect.AutoProtectRecordStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DiagnosisReport {

    fun build(context: Context): String {
        val sb = StringBuilder()
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

        sb.appendLine("=== MioLockKill 诊断报告 ===")
        sb.appendLine("生成时间：$now")
        sb.appendLine("App 版本：${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE})")
        sb.appendLine("包名：${context.packageName}")
        sb.appendLine("Android：${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        sb.appendLine("设备：${Build.MANUFACTURER} ${Build.MODEL}")
        sb.appendLine()

        // ========== 拦截配置 ==========
        sb.appendLine("=== 拦截配置 ===")
        try {
            val p = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
            sb.appendLine("拦截模式：${p.getString("preferred_auth_mode", "未设置")}")
            sb.appendLine("普通模式目标：${(p.getString("protection_last_pkg", "") ?: "").ifBlank { "未设置" }}")
            sb.appendLine("全面防护：${if (p.getBoolean("full_protection", false)) "开启" else "关闭"}")
            sb.appendLine("防护意图：${if (p.getBoolean("protection_intent_active", false)) "开" else "关"}")
        } catch (e: Exception) {}

        // 触发配置
        try {
            val normal = TriggerConfigStore.loadNormal(context)
            val full = TriggerConfigStore.loadFull(context)
            sb.appendLine()
            sb.appendLine("[普通模式触发]")
            sb.appendLine("  模式：${normal.modes.joinToString(" + ")}")
            sb.appendLine("  次数：${normal.clickCount}")
            sb.appendLine("  摇一摇阈值：${normal.shakeStrength}")
            sb.appendLine("  动作：${normal.actions.joinToString(" → ")}")
            sb.appendLine()
            sb.appendLine("[全面模式触发]")
            sb.appendLine("  模式：${full.modes.joinToString(" + ")}")
            sb.appendLine("  次数：${full.clickCount}")
            sb.appendLine("  摇一摇阈值：${full.shakeStrength}")
            sb.appendLine("  动作：${full.actions.joinToString(" → ")}")
        } catch (e: Exception) {
            sb.appendLine("触发配置读取失败：${e.message}")
        }
        sb.appendLine()

        // ========== 白名单 ==========
        sb.appendLine("=== 白名单 ===")
        try {
            val p = context.getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
            val builtin = p.getStringSet("builtin_whitelist", emptySet()) ?: emptySet()
            val user = p.getStringSet("user_whitelist", emptySet()) ?: emptySet()

            sb.appendLine("内置（${builtin.size} 个）：")
            builtin.sorted().forEach { sb.appendLine("  - $it") }
            sb.appendLine()
            sb.appendLine("用户（${user.size} 个）：")
            user.sorted().forEach { sb.appendLine("  - $it") }
        } catch (e: Exception) {
            sb.appendLine("白名单读取失败：${e.message}")
        }
        sb.appendLine()

        // ========== 自动防护 ==========
        sb.appendLine("=== 自动防护 ===")
        try {
            val a = context.getSharedPreferences("auto_protect_prefs", Context.MODE_PRIVATE)
            sb.appendLine("开关：${if (a.getBoolean("auto_protect_active", false)) "开启" else "关闭"}")
            sb.appendLine("音量检测：${if (a.getBoolean("detect_volume", true)) "开" else "关"}")
            sb.appendLine("壁纸检测：${if (a.getBoolean("detect_wallpaper", true)) "开" else "关"}")
            sb.appendLine("悬浮窗检测：${if (a.getBoolean("detect_overlay", true)) "开" else "关"}")
            sb.appendLine("无障碍弹窗检测：${if (a.getBoolean("detect_a11y_overlay", true)) "开" else "关"}")
            sb.appendLine("自动确认秒数：${a.getInt("auto_confirm_seconds", 5)}")
            sb.appendLine("动作序列：${a.getString("auto_action_sequence", "force_stop,delete")}")
            sb.appendLine("今日检测：${a.getInt("detected_today", 0)}")
            sb.appendLine("今日拦截：${a.getInt("blocked_today", 0)}")
        } catch (e: Exception) {
            sb.appendLine("自动防护读取失败：${e.message}")
        }
        try {
            val l = context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)
            sb.appendLine("拦截动画：${if (l.getBoolean("show_block_effect", true)) "开" else "关"}")
        } catch (e: Exception) {}
        sb.appendLine()

        // ========== 拦截历史 ==========
        sb.appendLine("=== 最近拦截历史（最多 50 条）===")
        try {
            val records = AutoProtectRecordStore.load(context).take(50)
            if (records.isEmpty()) {
                sb.appendLine("（无）")
            } else {
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                records.forEach { r ->
                    sb.appendLine("[${fmt.format(Date(r.timestamp))}] ${r.appName} (${r.packageName})")
                    sb.appendLine("  原因：${r.reason}")
                    sb.appendLine("  动作：${r.actionLabels}")
                    sb.appendLine("  结果：${if (r.success) "成功" else "失败"}")
                }
            }
        } catch (e: Exception) {
            sb.appendLine("拦截历史读取失败：${e.message}")
        }
        sb.appendLine()

        // ========== 权限 / 能力 ==========
        sb.appendLine("=== 权限 / 能力 ===")
        sb.appendLine("Root：${if (AuthModeManager.isRootAvailable()) "可用" else "不可用"}")
        sb.appendLine("Shizuku：${if (AuthModeManager.isShizukuAvailable()) "可用" else "不可用"}")
        sb.appendLine("无障碍：${if (MyAccessibilityService.getInstance() != null) "已开启" else "未开启"}")
        sb.appendLine("悬浮窗：${if (Settings.canDrawOverlays(context)) "已授权" else "未授权"}")
        sb.appendLine("所有文件访问：${if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (Environment.isExternalStorageManager()) "已授权" else "未授权"
        } else "无需"}")
        sb.appendLine()

        // ========== 系统服务 ==========
        sb.appendLine("=== 系统服务 ===")
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admins = dpm.activeAdmins ?: emptyList()
            sb.appendLine("设备管理员数量：${admins.size}")
            admins.forEach { sb.appendLine("  - ${it.packageName}") }
        } catch (e: Exception) {}
        sb.appendLine()

        // ========== AI / 主题 ==========
        sb.appendLine("=== AI / 主题 ===")
        try {
            val ai = AiProviderStore.getActive(context)
            sb.appendLine("AI 提供商：${ai?.let { "${it.name} (${it.model})" } ?: "未配置"}")
        } catch (e: Exception) {}
        try {
            val l = context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)
            sb.appendLine("UI 风格：${l.getString("ui_style", "MD3")}")
        } catch (e: Exception) {}
        sb.appendLine()

        // ========== 运行日志（最后 100 条）==========
        sb.appendLine("=== 运行日志（最近 100 条）===")
        try {
            val logs = AppLogger.logs.value.takeLast(100)
            if (logs.isEmpty()) {
                sb.appendLine("（无）")
            } else {
                logs.forEach { sb.appendLine(it.toString()) }
            }
        } catch (e: Exception) {
            sb.appendLine("日志读取失败：${e.message}")
        }
        sb.appendLine()

        sb.appendLine("=== 提示 ===")
        sb.appendLine("此报告用于问题诊断，不含 API Key 等敏感信息。")
        sb.appendLine("分享前请确认没有个人隐私。")

        return sb.toString()
    }
}
