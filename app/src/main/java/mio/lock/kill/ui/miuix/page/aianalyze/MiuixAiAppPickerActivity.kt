package mio.lock.kill.ui.miuix.page.aianalyze

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import mio.lock.kill.BaseActivity
import mio.lock.kill.ui.common.theme.AppThemeWrapper
import mio.lock.kill.ui.common.toast.MioToasterHolder
import mio.lock.kill.ui.common.toast.MioToasterHost
import mio.lock.kill.ui.md3.page.aianalyze.AiAnalyzeActivity

class MiuixAiAppPickerActivity : BaseActivity() {

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, MiuixAiAppPickerActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            AppThemeWrapper {
                MioToasterHost {
                    MiuixAiAppPickerScreen(
                        onBack = { finish() },
                        onPick = { pkg, label ->
                            MiuixAiAnalyzeActivity.start(this, pkg, label)
                            finish()
                        }
                    )
                }
            }
        }
    }
}
