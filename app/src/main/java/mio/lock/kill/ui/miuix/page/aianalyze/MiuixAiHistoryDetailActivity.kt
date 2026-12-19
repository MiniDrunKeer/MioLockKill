package mio.lock.kill.ui.miuix.page.aianalyze

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mio.lock.kill.BaseActivity
import mio.lock.kill.core.aianalyze.AiHistoryStore
import mio.lock.kill.ui.common.theme.AppThemeWrapper
import mio.lock.kill.ui.common.toast.MioToasterHolder
import mio.lock.kill.ui.common.toast.MioToasterHost
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MiuixAiHistoryDetailActivity : BaseActivity() {

    companion object {
        private const val EXTRA_ID = "id"
        fun start(context: Context, id: String) {
            context.startActivity(Intent(context, MiuixAiHistoryDetailActivity::class.java).apply {
                putExtra(EXTRA_ID, id)
            })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID) ?: run { finish(); return }

        setContent {
            AppThemeWrapper {
                MioToasterHost {
                    val entry = remember { AiHistoryStore.load(this).firstOrNull { it.id == id } }
                    if (entry == null) {
                        finish()
                    } else {
                        val colorScheme = MiuixTheme.colorScheme
                        val scrollBehavior = MiuixScrollBehavior()
                        Scaffold(
                            topBar = {
                                TopAppBar(
                                    title = entry.appName,
                                    scrollBehavior = scrollBehavior,
                                    navigationIcon = {
                                        IconButton(onClick = { finish() }, modifier = Modifier.size(40.dp)) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = colorScheme.onSurface)
                                        }
                                    }
                                )
                            }
                        ) { padding ->
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(padding)
                                    .padding(horizontal = 16.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Spacer(Modifier.height(4.dp))
                                MiuixReportCardPublic(
                                    report = entry.report,
                                    onCopy = { MioToasterHolder.show("已复制") }
                                )
                                Spacer(Modifier.height(24.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
