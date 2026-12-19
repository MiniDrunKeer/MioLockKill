package mio.lock.kill.ui.md3.page.aianalyze

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import mio.lock.kill.BaseActivity
import mio.lock.kill.ui.common.theme.AppThemeWrapper
import mio.lock.kill.ui.common.toast.MioToasterHost
import mio.lock.kill.ui.common.toast.MioToasterHolder

class AiAppPickerActivity : BaseActivity() {

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, AiAppPickerActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            AppThemeWrapper {
                MioToasterHost {
                    AiAppPickerScreen(
                        onBack = { finish() },
                        onPick = { pkg, label ->
                            AiAnalyzeActivity.start(this, pkg, label)
                            finish()
                        }
                    )
                }
            }
        }
    }
}
