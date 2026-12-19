package mio.lock.kill

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import mio.lock.kill.ui.MiuixThemeManager
import mio.lock.kill.ui.UiStyle
import mio.lock.kill.ui.common.theme.AppThemeWrapper
import mio.lock.kill.ui.md3.page.selector.AppSelectorScreen
import mio.lock.kill.ui.miuix.page.selector.MiuixAppSelectorScreen

class AppSelectorActivity : mio.lock.kill.BaseActivity() {

    companion object {
        const val RESULT_PACKAGE_NAME = "result_package_name"
        const val RESULT_APP_NAME = "result_app_name"
        const val RESULT_PACKAGE_NAMES = "result_package_names"
        const val RESULT_APP_NAMES = "result_app_names"
        const val EXTRA_MODE = "selection_mode"
        const val MODE_SINGLE = "single"
        const val MODE_MULTI = "multi"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val isMultiSelect = intent.getStringExtra(EXTRA_MODE) == MODE_MULTI
        val selfPackage = packageName

        setContent {
            val uiStyle by MiuixThemeManager.uiStyle.collectAsState()

            AppThemeWrapper {
                val onResult: (List<mio.lock.kill.ui.common.viewmodel.selector.AppInfo>) -> Unit = { apps ->
                    val filtered = apps.filter { it.packageName != selfPackage }
                    if (filtered.isEmpty()) {
                        setResult(RESULT_CANCELED)
                        finish()
                    } else {
                        val result = Intent()

                        // ★ 关键：区分单选 / 多选
                        // 单选模式 → 用单数 extra
                        // 多选模式（即使只选 1 个）→ 用复数 extra
                        if (!isMultiSelect && filtered.size == 1) {
                            result.putExtra(RESULT_PACKAGE_NAME, filtered[0].packageName)
                            result.putExtra(RESULT_APP_NAME, filtered[0].appName)
                        } else {
                            val pkgNames = filtered.map { it.packageName }.joinToString(",")
                            val appNames = filtered.map { it.appName }.joinToString(",")
                            result.putExtra(RESULT_PACKAGE_NAMES, pkgNames)
                            result.putExtra(RESULT_APP_NAMES, appNames)
                        }
                        setResult(RESULT_OK, result)
                        finish()
                    }
                }

                val onCancel: () -> Unit = {
                    setResult(RESULT_CANCELED)
                    finish()
                }

                when (uiStyle) {
                    UiStyle.MD3 -> AppSelectorScreen(
                        isMultiSelect = isMultiSelect,
                        onResult = onResult,
                        onCancel = onCancel
                    )
                    UiStyle.MIUIX -> MiuixAppSelectorScreen(
                        isMultiSelect = isMultiSelect,
                        onResult = onResult,
                        onCancel = onCancel
                    )
                }
            }
        }
    }
}