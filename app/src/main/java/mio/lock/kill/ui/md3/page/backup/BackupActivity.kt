package mio.lock.kill.ui.md3.page.backup

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import mio.lock.kill.BaseActivity
import mio.lock.kill.ui.MiuixThemeManager
import mio.lock.kill.ui.UiStyle
import mio.lock.kill.ui.common.theme.AppThemeWrapper
import mio.lock.kill.ui.common.toast.MioToasterHolder
import mio.lock.kill.ui.common.toast.MioToasterHost
import mio.lock.kill.ui.miuix.page.backup.MiuixBackupScreen

class BackupActivity : BaseActivity() {

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, BackupActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val uiStyle by MiuixThemeManager.uiStyle.collectAsState()

            AppThemeWrapper {
                MioToasterHost {
                    when (uiStyle) {
                        UiStyle.MD3 -> Md3BackupScreen(
                            onBack = { finish() },
                            onToast = { MioToasterHolder.show(it) }
                        )
                        UiStyle.MIUIX -> MiuixBackupScreen(
                            onBack = { finish() },
                            onToast = { MioToasterHolder.show(it) }
                        )
                    }
                }
            }
        }
    }
}
