package mio.lock.kill.ui.miuix.page.aianalyze

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import mio.lock.kill.BaseActivity
import mio.lock.kill.ui.common.theme.AppThemeWrapper
import mio.lock.kill.ui.common.toast.MioToasterHolder
import mio.lock.kill.ui.common.toast.MioToasterHost

class MiuixAiAnalyzeActivity : BaseActivity() {

    companion object {
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_LABEL = "label"

        fun start(context: Context, packageName: String, appLabel: String) {
            context.startActivity(Intent(context, MiuixAiAnalyzeActivity::class.java).apply {
                putExtra(EXTRA_PKG, packageName)
                putExtra(EXTRA_LABEL, appLabel)
            })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkg = intent.getStringExtra(EXTRA_PKG) ?: run { finish(); return }
        val label = intent.getStringExtra(EXTRA_LABEL) ?: pkg

        setContent {
            AppThemeWrapper {
                MioToasterHost {
                    MiuixAiAnalyzeScreen(
                        packageName = pkg,
                        appLabel = label,
                        onBack = { finish() },
                        onToast = { MioToasterHolder.show(it) }
                    )
                }
            }
        }
    }
}
