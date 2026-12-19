package mio.lock.kill.ui.common.onboarding.miuix.stage

import androidx.compose.runtime.Composable
import mio.lock.kill.core.shell.StellarAuth

@Composable
fun MiuixPermissionStage(onCanNext: (Boolean) -> Unit) {
    // 只做最基础的占位，防止编译报错
    StellarAuth.isBinderAlive()
    onCanNext(true)
}
