package mio.lock.kill.ui.miuix.page.aianalyze

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import mio.lock.kill.BaseActivity
import mio.lock.kill.ui.common.theme.AppThemeWrapper
import mio.lock.kill.ui.common.toast.MioToasterHolder
import mio.lock.kill.ui.common.toast.MioToasterHost

class MiuixAiAnalyzeHubActivity : BaseActivity() {

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, MiuixAiAnalyzeHubActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            AppThemeWrapper {
                MioToasterHost {
                    MiuixAiAnalyzeHubScreen(
                        onBack = { finish() },
                        onStartPick = { MiuixAiAppPickerActivity.start(this) },
                        onOpenHistory = { entry -> MiuixAiHistoryDetailActivity.start(this, entry.id) },
                        onToast = { MioToasterHolder.show(it) }
                    )
                }
            }
        }
    }
}
