package mio.lock.kill.ui.md3.page.aianalyze

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mio.lock.kill.BaseActivity
import mio.lock.kill.core.aianalyze.AiHistoryStore
import mio.lock.kill.ui.common.theme.AppThemeWrapper
import mio.lock.kill.ui.common.toast.MioToasterHolder
import mio.lock.kill.ui.common.toast.MioToasterHost

class AiHistoryDetailActivity : BaseActivity() {

    companion object {
        private const val EXTRA_ID = "id"
        fun start(context: Context, id: String) {
            context.startActivity(Intent(context, AiHistoryDetailActivity::class.java).apply {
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
                        Scaffold(
                            topBar = {
                                TopAppBar(
                                    title = { Text(entry.appName) },
                                    navigationIcon = {
                                        IconButton(onClick = { finish() }) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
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
                                ReportCard(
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
