package mio.lock.kill

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.firstaid.FirstAidHelper
import java.io.File

/**
 * 急救箱 Activity。
 *
 * 无界面：
 *   1. 检查 Stellar / Root 是否可用
 *   2. 可用 → 后台执行 first_aid.sh → 写日志 → Toast → finish()
 *   3. 不可用 → 跳转“启动内置 ADB”页面（AdbSetupActivity，你未实现时用 Toast 占位）
 */
class FirstAidActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. 检查特权通道
        if (!FirstAidHelper.canRunScript()) {
    Toast.makeText(
        this,
        "Stellar / Root 不可用，请先启动内置 ADB",
        Toast.LENGTH_LONG
    ).show()
    finish()
    return
}

        // 2. 后台执行脚本
        lifecycleScope.launch {
            val output = withContext(Dispatchers.IO) {
                try {
                    FirstAidHelper.runFirstAidScript(this@FirstAidActivity)
                } catch (t: Throwable) {
                    "❌ 执行异常: ${t.message}"
                }
            }

            // 3. 写日志
            withContext(Dispatchers.IO) {
                try {
                    File(filesDir, "first_aid_last.log").writeText(output)
                } catch (_: Throwable) {}
            }

            // 4. Toast + finish
            Toast.makeText(
                this@FirstAidActivity,
                "急救完成，详见 first_aid_last.log",
                Toast.LENGTH_SHORT
            ).show()
            finish()
        }
    }
}