package mio.lock.kill.ui.miuix.page.setting.component

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card

@Composable
fun MiuixEffectSection() {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("lock_killer_settings", Context.MODE_PRIVATE)
    }

    var useBlur by remember { mutableStateOf(prefs.getBoolean("miuix_use_blur", true)) }
    var useFloatingBottomBar by remember {
        mutableStateOf(prefs.getBoolean("miuix_floating_bottom_bar", false))
    }

    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp),
        insideMargin = PaddingValues(0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MiuixSwitchRow(
                icon = Icons.Outlined.BlurOn,
                title = "模糊",
                description = "启用顶栏和底栏的模糊效果",
                checked = useBlur,
                onCheckedChange = {
                    useBlur = it
                    prefs.edit().putBoolean("miuix_use_blur", it).apply()
                }
            )

            MiuixSwitchRow(
                icon = Icons.Outlined.AutoAwesome,
                title = "悬浮底栏",
                description = "使用液态玻璃效果的 Apple 风格悬浮底栏",
                checked = useFloatingBottomBar,
                onCheckedChange = {
                    useFloatingBottomBar = it
                    prefs.edit().putBoolean("miuix_floating_bottom_bar", it).apply()
                    prefs.edit().putBoolean("miuix_liquid_glass", it).apply()
                }
            )
        }
    }
}