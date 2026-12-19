package dev.stellar.hijack

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import mio.lock.kill.R
import mio.lock.kill.ui.ThemeManager
import mio.lock.kill.ui.ThemeMode
import mio.lock.kill.ui.common.theme.rememberAppColorScheme
import roro.stellar.Stellar
import roro.stellar.StellarApiConstants
import kotlin.concurrent.thread

class AuthDialogActivity : ComponentActivity() {

    private var uid = -1
    private var pid = -1
    private var requestCode = -1
    private var permission = StellarApiConstants.PERMISSION_STELLAR
    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setFinishOnTouchOutside(false)

        // ★ intent 非法则直接结束，不渲染任何 UI
        if (!readIntent()) {
            finish()
            return
        }

        // ★ 用 OnBackPressedDispatcher 替代已废弃的 onBackPressed()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                answer(false, false)
            }
        })

        val info: ApplicationInfo? = intent?.getParcelableExtra("applicationInfo")
        val appLabel = runCatching {
            if (info != null) packageManager.getApplicationLabel(info).toString()
            else packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
        val appPkg = info?.packageName ?: packageName
        val appIcon = runCatching {
            (if (info != null) packageManager.getApplicationIcon(info)
            else packageManager.getApplicationIcon(packageName))
                .toBitmap(96, 96).asImageBitmap()
        }.getOrNull()

        setContent {
            val themeSettings by ThemeManager.settings.collectAsState()
            val isDark = when (themeSettings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val colorScheme = rememberAppColorScheme(themeSettings, isDark)

            MaterialTheme(colorScheme = colorScheme) {
                AuthDialogContent(
                    appLabel = appLabel,
                    appPkg = appPkg,
                    appIcon = appIcon,
                    permission = permission,
                    onAllow = { answer(true, false) },
                    onOnce = { answer(true, true) },
                    onDeny = { answer(false, false) },
                )
            }
        }
    }

    /**
     * ★ 解析并校验 intent。返回 false 表示非法，调用方应 finish。
     *
     * 防护目标：外部 App 可伪造 REQUEST_PERMISSION intent 拉起本 Activity，
     * 用 `applicationInfo.uid` + PackageManager 反查做交叉校验，提高伪造门槛。
     *
     * 注意：真正可靠的校验必须在服务端（reply 时用 Binder.getCallingUid()
     * 对比挂起请求的 uid），这里只是客户端侧的第一道门槛。
     */
    private fun readIntent(): Boolean {
        val it: Intent = intent ?: return false

        uid = it.getIntExtra("uid", -1)
        pid = it.getIntExtra("pid", -1)
        requestCode = it.getIntExtra("requestCode", -1)
        permission = it.getStringExtra("permission") ?: StellarApiConstants.PERMISSION_STELLAR

        if (pid <= 0 || requestCode < 0) return false
        if (permission != StellarApiConstants.PERMISSION_STELLAR && permission != "shizuku") return false

        // 以 applicationInfo 为准反查真实 uid
        @Suppress("DEPRECATION")
        val info: ApplicationInfo? = it.getParcelableExtra("applicationInfo")
        val realUid: Int = info?.uid
            ?: it.`package`?.let { pkg ->
                runCatching { packageManager.getApplicationInfo(pkg, 0).uid }.getOrNull()
            }
            ?: -1

        if (realUid <= 0 || uid != realUid) return false

        return true
    }

    private fun answer(allowed: Boolean, onetime: Boolean) {
        if (answered) return
        answered = true

        // ★ 先 finish，避免 binder 不通时用户被卡 4 秒无法关闭
        finish()

        thread(name = "auth-dialog-reply") {
            val deadline = System.currentTimeMillis() + 4000
            while (!Stellar.pingBinder() && System.currentTimeMillis() < deadline) Thread.sleep(100)

            val data = Bundle().apply {
                putBoolean(StellarApiConstants.REQUEST_PERMISSION_REPLY_ALLOWED, allowed)
                putBoolean(StellarApiConstants.REQUEST_PERMISSION_REPLY_IS_ONETIME, onetime)
                putString(StellarApiConstants.REQUEST_PERMISSION_REPLY_PERMISSION, permission)
            }
            runCatching { Stellar.dispatchPermissionConfirmationResult(uid, pid, requestCode, data) }
        }
    }
}

// ================= 雌小鬼语录 =================

private object ZakoLines {

    private val ASK = arrayOf(
        "诶——「%s」这种杂鱼也想碰本小姐的特权？(￣▽￣)~*",
        "哈？「%s」？杂鱼主人你确定没点错东西？(｡ŏ_ŏ)",
        "「%s」在请求特权耶……本小姐要考虑一下要不要理它～(￣^￣)",
        "区区「%s」也想要 shell？杂鱼杂鱼～(￣ω￣;)",
        "「%s」敲门啦——真拿你没办法，点哪个好呢？(｡•́︿•̀｡)",
        "啊啦，「%s」想要特权？杂鱼主人你来替它求情吗～(￣▽￣)",
    )

    private val STELLAR_PERM = arrayOf(
        "给了之后本小姐就能用 shell 身份帮它跑命令啦，杂鱼主人想清楚哦～",
        "授权后它能以 shell 身份执行命令，杂鱼主人别后悔～(￣▽￣)",
        "本小姐会把 shell 借给它，杂鱼主人要负责到底哦～",
    )

    private val SHIZUKU_PERM = arrayOf(
        "给了之后它就能蹭本小姐的 Shizuku 兼容层，杂鱼主人想清楚～",
        "Shizuku 兼容层借给它用，别让本小姐失望哦～(￣ω￣)",
        "授权后它能用 Shizuku 兼容层，杂鱼主人可别乱给～",
    )

    fun askLine(appLabel: String): String = ASK.random().format(appLabel)

    fun permLine(permission: String): String =
        if (permission == "shizuku") SHIZUKU_PERM.random() else STELLAR_PERM.random()
}

// ================= Compose =================

@Composable
private fun AuthDialogContent(
    appLabel: String,
    appPkg: String,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    permission: String,
    onAllow: () -> Unit,
    onOnce: () -> Unit,
    onDeny: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    val titleLine = remember { ZakoLines.askLine(appLabel) }
    val permLine = remember { ZakoLines.permLine(permission) }

    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    // 弹窗展开弹性
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.82f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "dialogScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dialogAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .scale(scale),
            shape = RoundedCornerShape(28.dp),
            color = scheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .alpha(alpha),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    if (appIcon != null) {
                        Image(
                            bitmap = appIcon,
                            contentDescription = appLabel,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(18.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Box(
                            Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(scheme.primaryContainer)
                        )
                    }
                    Image(
                        painter = painterResource(R.drawable.zakko),
                        contentDescription = null,
                        modifier = Modifier
                            .offset(x = 8.dp, y = 8.dp)
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }

                Spacer(Modifier.height(20.dp))

                Text(
                    text = titleLine,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                    lineHeight = 28.sp
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = permLine,
                    fontSize = 14.sp,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = appPkg,
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(28.dp))

                GroupButton(
                    text = "允许",
                    topShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    onClick = onAllow
                )
                Spacer(Modifier.height(2.dp))
                GroupButton(
                    text = "仅本次",
                    onClick = onOnce
                )
                Spacer(Modifier.height(2.dp))
                GroupButton(
                    text = "拒绝",
                    bottomShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                    onClick = onDeny
                )
            }
        }
    }
}

@Composable
private fun GroupButton(
    text: String,
    topShape: RoundedCornerShape? = null,
    bottomShape: RoundedCornerShape? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    val shape = when {
        topShape != null -> topShape
        bottomShape != null -> bottomShape
        else -> RoundedCornerShape(0.dp)
    }

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    // ★ 按钮弹性动画
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "btnScale"
    )

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .scale(scale),
        shape = shape,
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
        interactionSource = interaction
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onPrimaryContainer
            )
        }
    }
}