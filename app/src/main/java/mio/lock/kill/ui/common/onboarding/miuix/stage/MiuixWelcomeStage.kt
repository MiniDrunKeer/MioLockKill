package mio.lock.kill.ui.common.onboarding.miuix.stage

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.data.NoticeResult
import mio.lock.kill.ui.common.viewmodel.update.NoticeRepository
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixWelcomeStage(onCanNext: (Boolean) -> Unit) {
    var loading by remember { mutableStateOf(true) }
    var content by remember { mutableStateOf<String?>(null) }
    val colorScheme = MiuixTheme.colorScheme

    LaunchedEffect(Unit) {
        when (val r = NoticeRepository.fetchNotice()) {
            is NoticeResult.Success -> content = r.notice.content
            is NoticeResult.Failure -> {}
        }
        loading = false
        onCanNext(true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(24.dp))
            Text("欢迎使用澪御", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(
                "接下来几步会带你完成初始化配置，很快就好~",
                fontSize = 15.sp,
                color = colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(32.dp))
            Text("远程公告", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    when {
                        loading -> CircularProgressIndicator(
                            modifier = Modifier
                                .size(24.dp)
                                .align(Alignment.Center)
                        )
                        content.isNullOrBlank() -> Text(
                            "暂无公告",
                            fontSize = 13.sp,
                            color = colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        else -> Text(content!!, fontSize = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
