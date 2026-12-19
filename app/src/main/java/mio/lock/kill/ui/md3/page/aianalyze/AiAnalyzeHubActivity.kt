package mio.lock.kill.ui.md3.page.aianalyze

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import mio.lock.kill.BaseActivity
import mio.lock.kill.core.aianalyze.AiHistoryEntry
import mio.lock.kill.ui.common.theme.AppThemeWrapper
import mio.lock.kill.ui.common.toast.MioToasterHolder
import mio.lock.kill.ui.common.toast.MioToasterHost

class AiAnalyzeHubActivity : BaseActivity() {

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, AiAnalyzeHubActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            AppThemeWrapper {
                MioToasterHost {
                    AiAnalyzeHubScreen(
                        onBack = { finish() },
                        onStartPick = {
                            val style = mio.lock.kill.ui.MiuixThemeManager.uiStyle.value
                            if (style == mio.lock.kill.ui.UiStyle.MIUIX) {
                                mio.lock.kill.ui.miuix.page.aianalyze.MiuixAiAppPickerActivity.start(this)
                            } else {
                                AiAppPickerActivity.start(this)
                            }
                        },
                        onOpenHistory = { entry -> AiHistoryDetailActivity.start(this, entry.id) },
                        onToast = { MioToasterHolder.show(it) }
                    )
                }
            }
        }
    }
}
