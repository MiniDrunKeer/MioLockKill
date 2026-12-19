package mio.lock.kill

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity

open class BaseActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyHideFromRecents()
    }

    override fun onResume() {
        super.onResume()
        applyHideFromRecents()
    }

    /**
     * 根据设置动态隐藏/显示最近任务卡片
     */
    fun applyHideFromRecents() {
        val hide = getSharedPreferences("lock_killer_settings", MODE_PRIVATE)
            .getBoolean("hide_from_recents", false)
        setExcludeFromRecentsCompat(hide)
    }

    /**
     * 反射调用 AppTask.setExcludeFromRecents(boolean)
     * 避免编译期 API 依赖
     */
    private fun setExcludeFromRecentsCompat(exclude: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return

        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val tasks = am.appTasks ?: return

            for (task in tasks) {
                try {
                    // 1. 取 taskInfo（可能为 null）
                    val taskInfo = task.taskInfo ?: continue
                    val baseIntent = taskInfo.baseIntent ?: continue
                    val component = baseIntent.component ?: continue

                    // 2. 只处理自己的 task
                    if (component.packageName != packageName) continue

                    // 3. 反射调用 setExcludeFromRecents(boolean)
                    val method = task.javaClass.getMethod(
                        "setExcludeFromRecents", Boolean::class.javaPrimitiveType
                    )
                    method.isAccessible = true
                    method.invoke(task, exclude)
                } catch (e: Exception) {
                    android.util.Log.w("BaseActivity", "单个 task 处理失败: ${e.message}")
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("BaseActivity", "setExcludeFromRecents 失败: ${e.message}")
        }
    }
}