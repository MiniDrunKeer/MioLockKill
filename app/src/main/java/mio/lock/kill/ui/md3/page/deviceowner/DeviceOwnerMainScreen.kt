package mio.lock.kill.ui.md3.page.deviceowner

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mio.lock.kill.core.shell.ShizukuHelper
import mio.lock.kill.core.shell.StellarAuth
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer


/** 与本应用 Manifest 中声明的 DeviceAdminReceiver 对应 */
internal fun adminComponent(context: Context): ComponentName =
    ComponentName(context.packageName, "mio.lock.kill.admin.DaReceiver")


data class BlockerInfo(
    val title: String,
    val description: String,
    val solution: String,
    val type: BlockerType
)

enum class BlockerType { ACCOUNT, MULTI_USER, EXISTING_DO, SYSTEM_ERROR }

/** 激活类型 */
enum class ActiveKind(val label: String, val description: String) {
    DEVICE_OWNER("设备所有者", "管理整台设备，权限最大，一台设备只能有一个"),
    PROFILE_OWNER("资料所有者", "只管理当前用户的工作资料，可与设备所有者共存")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceOwnerMainScreen(onBackToToolbox: () -> Unit) {
    var currentTab by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    var isOwner by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // 设备所有者和资料所有者都算"已激活"，界面统一按已激活处理
        isOwner = try {
            dpm.isDeviceOwnerApp(context.packageName) ||
                dpm.isProfileOwnerApp(context.packageName)
        } catch (e: Exception) { false }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    icon = { Icon(Icons.Default.Home, null) },
                    label = { Text("激活", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = { currentTab = 1 },
                    icon = { Icon(Icons.Default.VerifiedUser, null) },
                    label = { Text("防护", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = { Icon(Icons.Default.Apps, null) },
                    label = { Text("应用管理", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = currentTab == 3,
                    onClick = { currentTab = 3 },
                    icon = { Icon(Icons.Default.Info, null) },
                    label = { Text("关于", fontSize = 11.sp) }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (currentTab) {
                0 -> DOActivateTab(isOwner, onOwnerChanged = { isOwner = it })
                1 -> DOProtectTab(isOwner, onGoActivate = { currentTab = 0 })
                2 -> DOAppsManageTab(isOwner, onGoActivate = { currentTab = 0 })
                3 -> DOAboutTab()
            }
        }
    }
}

// ============================================================================
// 设备所有者主卡片 —— 与主防护页 GuardHeroCard 同构
// ============================================================================

/**
 * 激活页唯一的主角卡片。
 *
 * 视觉完全对齐 protect/component/GuardHeroCard：
 *  - RoundedCornerShape(28.dp) 大圆角
 *  - primaryContainer / surfaceContainerHigh 容器色，不用 primary 实色
 *  - drawBehind 同心圆环细线（Nova 的线条语言）
 *  - 标题头 + 通栏主按钮的上下结构
 *
 * 与原版的区别：
 *  - 激活只有「一个按钮」，不再弹类型/目标选择框，默认激活本应用
 *  - 不在激活前做环境检查，只有失败后才拉取阻碍项
 */
@Composable
internal fun DoHeroCard(
    isOwner: Boolean,
    isBusy: Boolean,
    phaseText: String,
    subtitle: String,
    adminComponent: String,
    protectCount: Int,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme

    val container by animateColorAsState(
        targetValue = if (isOwner) cs.primaryContainer else cs.surfaceContainerHigh,
        animationSpec = tween(320),
        label = "doHeroBg"
    )
    val content by animateColorAsState(
        targetValue = if (isOwner) cs.onPrimaryContainer else cs.onSurface,
        animationSpec = tween(320),
        label = "doHeroFg"
    )
    val contentSoft = content.copy(alpha = 0.68f)

    val breath = rememberInfiniteTransition(label = "doBreath")
    val glow by breath.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "doGlow"
    )
    val badgeScale by animateFloatAsState(
        targetValue = if (isOwner) 1f else 0.94f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "doBadgeScale"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = container,
        contentColor = content
    ) {
        Box(
            Modifier.drawBehind {
                // 与守护卡片一致的同心圆环，只做很淡的层次
                val base = size.minDimension
                val cx = size.width - base * 0.14f
                val cy = base * 0.14f
                for (i in 1..3) {
                    drawCircle(
                        color = content.copy(alpha = 0.08f),
                        radius = base * (0.24f + i * 0.19f),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.5f)
                    )
                }
            }
        ) {
            Column(Modifier.fillMaxWidth()) {

                // ================= 上半：状态 + 主按钮 =================
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 148.dp)
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .graphicsLayer {
                                    scaleX = badgeScale
                                    scaleY = badgeScale
                                }
                                .clip(CircleShape)
                                .background(
                                    if (isOwner) cs.primary.copy(alpha = 0.18f * glow)
                                    else content.copy(alpha = 0.10f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = if (isOwner) cs.primary else content.copy(alpha = 0.75f),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = phaseText,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = contentSoft
                            )
                        }
                        // 右侧状态点
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isOwner) cs.primary else content.copy(alpha = 0.28f)
                                )
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = onPrimaryAction,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.primary,
                            contentColor = cs.onPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = cs.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("处理中…", fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                if (isOwner) "关闭设备所有者" else "激活设备所有者",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }

                // ================= 下半：统计（已激活时） =================
                if (isOwner) {
                    HorizontalDivider(color = content.copy(alpha = 0.12f))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DoStatTile("管理员组件", adminComponent, content, Modifier.weight(1f))
                        DoStatTile("防护策略", protectCount.toString(), content, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** 底部统计小磁贴，与 ModeTile 同样的内嵌观感 */
@Composable
private fun DoStatTile(
    label: String,
    value: String,
    content: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(content.copy(alpha = 0.08f))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black,
            color = content
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = content.copy(alpha = 0.72f)
        )
    }
}
// ========== Tab 1: 激活（单按钮 + 失败后体检） ==========

/**
 * 激活页。
 *
 * 交互模型已简化：
 *  - 只有一个主按钮。「激活」直接尝试，不做任何预检查
 *  - 失败后自动采集环境并列出阻碍项，让用户知道具体卡在哪
 *  - 已激活时同一个按钮变成「关闭」
 *
 * 环境探测仍然全量保留（pm list users / dumpsys account /
 * dpm list-owners / dumpsys device_policy 四条命令分开解析），
 * 只是触发时机从「点击前」挪到了「失败后」。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DOActivateTab(isOwner: Boolean, onOwnerChanged: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    var isLoading by remember { mutableStateOf(false) }
    /** 阶段的文案，用于主卡片标题 */
    var phaseText by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    /** 本应用注册在系统里的设备管理员组件（自实现，与第三方框架无关） */
    val adminComp = remember { DpmActions.admin(context).flattenToShortString() }
    /** 已启用的防护策略数量 */
    var protectCount by remember { mutableIntStateOf(0) }
    var blockers by remember { mutableStateOf<List<BlockerInfo>>(emptyList()) }

    /** 环境检查的原始输出，供长按查看 */
    var rawOutputs by remember { mutableStateOf<List<RawSection>>(emptyList()) }
    var showRawDialog by remember { mutableStateOf<RawSection?>(null) }

    /** 转让设备所有者 */
    var showTransferPicker by remember { mutableStateOf(false) }
    var transferring by remember { mutableStateOf(false) }

    /** 转让结果详情：失败时用可滚动弹窗展示完整信息 */
    var transferResult by remember { mutableStateOf<TransferResult?>(null) }

    // 标题与副标题跟随状态与阶段
    LaunchedEffect(isOwner, isLoading, isError) {
        phaseText = when {
            isLoading -> "正在激活…"
            isOwner -> "设备所有者已激活"
            isError -> "激活失败"
            else -> "尚未激活"
        }
        subtitle = when {
            isLoading -> "正在通过特权通道注册设备所有者"
            isOwner -> "已获得系统级管理权限"
            isError -> "下方列出了具体原因，处理后重试"
            else -> "点击下方按钮即可激活，无需预先检查"
        }
    }

    // 动态统计已启用的防护策略数
    LaunchedEffect(isOwner) {
        if (isOwner) {
            withContext(Dispatchers.IO) {
                // 统计已启用的策略：全局限制 + 三个硬件开关
                protectCount = runCatching {
                    val ex = DpmActions.queryGlobalRestrictions(context)
                    var n = ex.size
                    if (DpmActions.isCameraDisabled(context)) n++
                    if (DpmActions.isScreenCaptureDisabled(context)) n++
                    if (DpmActions.isStatusBarDisabled(context)) n++
                    n
                }.getOrDefault(0)
            }
        }
    }

    /**
     * 环境检查。
     *
     * 只在**激活失败之后**由代码自动调用，不再有独立的「环境检查」按钮。
     * 返回解析出的阻碍项，同时把原始输出存进 rawOutputs 供长按查看。
     *
     * 三个命令分开发、分开解析：旧实现把所有输出拼成一个大字符串做全局正则，
     * `UserInfo{0:...}` 会同时出现在 dumpsys account 和 pm list users 中，
     * 同一条用户信息被统计两次，单用户设备也会误报「检测到多用户」。
     */
    suspend fun runEnvCheck(): List<BlockerInfo> {
        suspend fun run(cmd: String): String =
            withContext(Dispatchers.IO) {
                if (StellarAuth.isBinderAlive()) {
                    ShizukuHelper.execute(cmd) ?: ""
                } else {
                    try {
                        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
                        val out = p.inputStream.bufferedReader().readText()
                        p.waitFor()
                        out
                    } catch (e: Exception) {
                        "SU_ERROR: " + e.message
                    }
                }
            }

        val usersOut = run("pm list users")
        val accountOut = run("dumpsys account")
        val policyOut = run("dumpsys device_policy")
        // dpm list-owners 是判断「是否已有设备所有者」的权威来源，
        // dumpsys device_policy 在未激活时根本没有 `Device Owner:` 行
        val ownersOut = run("dpm list-owners")

        rawOutputs = listOf(
            RawSection("多用户检查", "pm list users", usersOut),
            RawSection("账户检查", "dumpsys account", accountOut),
            RawSection("设备所有者", "dpm list-owners", ownersOut),
            RawSection("设备策略", "dumpsys device_policy", policyOut)
        )

        val allFailed = listOf(usersOut, accountOut, policyOut)
            .all { it.isBlank() || it.contains("SU_ERROR") }
        if (allFailed) {
            return listOf(
                BlockerInfo(
                    title = "无法获取权限",
                    description = "Stellar 与 Root 通道均不可用，无法读取设备环境。",
                    solution = "在「工具箱 → Shizuku」启动 Stellar 服务；" +
                        "或确认 Magisk / KernelSU 已对本应用放行 su 授权。",
                    type = BlockerType.SYSTEM_ERROR
                )
            )
        }

        val found = mutableListOf<BlockerInfo>()

        // ---------- 1. 多用户：只解析 pm list users，按 userId 去重 ----------
        val userIds = Regex("""UserInfo\{(\d+):""")
            .findAll(usersOut)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .toSortedSet()
        if (userIds.size > 1) {
            found += BlockerInfo(
                title = "检测到多用户 / 分身空间",
                description = "设备所有者只能在单一主用户下激活，当前存在 " +
                    userIds.size + " 个用户：" +
                    userIds.joinToString("、") { "用户 " + it },
                solution = "前往系统设置的多用户 / 应用分身，关闭并删除所有副用户后重启设备。",
                type = BlockerType.MULTI_USER
            )
        }

        // ---------- 2. 账户：只解析 dumpsys account 的 Accounts: 段 ----------
        val accounts = parseAccounts(accountOut)
        if (accounts.isNotEmpty()) {
            val names = accounts.joinToString("\n") { pair ->
                val kind = if (pair.second.contains("google")) "Google" else pair.second
                "• " + pair.first + "（" + kind + "）"
            }
            found += BlockerInfo(
                title = "设备上存在 " + accounts.size + " 个账户",
                description = "激活设备所有者要求设备上不能有任何账户。\n" + names,
                solution = "前往系统设置 → 账户，删除上述全部账户（尤其是 Google 与企业账户），然后重启再试。",
                type = BlockerType.ACCOUNT
            )
        }

        // ---------- 3. 已有设备所有者 ----------
        val existingDo = parseOwners(ownersOut) ?: parseDeviceOwner(policyOut)
        if (existingDo != null) {
            val self = existingDo.startsWith(context.packageName)
            found += BlockerInfo(
                title = if (self) "本应用已是设备所有者" else "已存在其他设备所有者",
                description = if (self) {
                    "当前设备所有者就是本应用，无需重复激活。\n所有者：" + existingDo
                } else {
                    "设备所有者具有排他性，同一台设备只能有一个。\n当前所有者：" + existingDo
                },
                solution = if (self) {
                    "如需重新激活，请先用「关闭设备所有者」解除，再重新激活。"
                } else {
                    "请在原管理器中关闭其设备所有者身份，或用 ADB 执行：\ndpm remove-active-admin " +
                        existingDo + "\n解除后重启设备再试。"
                },
                type = BlockerType.EXISTING_DO
            )
        }

        return found
    }

    /**
     * 激活：不做任何前置检查，直接尝试。
     * 失败后自动拉起环境检查，把原因摆出来。
     */
    fun activateDO() {
        if (isLoading) return
        isLoading = true
        isError = false
        toastMsg = null
        blockers = emptyList()
        rawOutputs = emptyList()

        scope.launch {
            /*
             * 组件名必须是 Manifest 里真正声明了 BIND_DEVICE_ADMIN 的那个 receiver。
             * 旧代码写的是 旧的守护服务类 —— 这个类不存在，
             * dpm 会直接抛 IllegalArgumentException: Invalid component ... for device owner。
             */
            val component = adminComponent(context)
            val flatten = component.flattenToString()
            val cmd = "dpm set-device-owner " + flatten

            val result = withContext(Dispatchers.IO) {
                if (StellarAuth.isBinderAlive()) {
                    ShizukuHelper.execute(cmd)
                } else {
                    try {
                        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
                        val out = p.inputStream.bufferedReader().readText()
                        p.waitFor()
                        out
                    } catch (e: Exception) {
                        "SU_ERROR: " + e.message
                    }
                }
            }

            // 命令行说成功不一定真成功，再用 DPM 复查一次
            val reallyOwner = try {
                dpm.isDeviceOwnerApp(context.packageName)
            } catch (e: Exception) {
                false
            }

            val success = reallyOwner || result?.contains("Success", ignoreCase = true) == true

            if (success) {
                isLoading = false
                isError = false
                toastMsg = "设备所有者激活成功！"
                onOwnerChanged(true)
            } else {
                // 失败：先给结论，再自动体检补上具体原因
                toastMsg = buildFailureMessage(result, flatten)
                val found = runEnvCheck()
                blockers = found
                if (found.isNotEmpty()) {
                    toastMsg = "激活失败，已定位到 " + found.size + " 个阻碍项，请按下方提示处理。"
                }
                isLoading = false
                isError = true
            }
        }
    }

    /**
     * 把设备所有者交给目标应用。
     *
     * 两条路径：
     *  ① 直接转让：transferOwnership（无需 root，但目标必须声明 support-transfer-ownership）
     *  ② Shizuku/Root 模式：set-active-admin + remove-active-admin + set-device-owner
     * 先试 ①，失败再走 ②。
     */
    fun transferOwnership(target: ComponentName) {
        if (transferring) return
        transferring = true
        scope.launch(Dispatchers.IO) {
            val log = StringBuilder()
            var ok = false
            var msg = ""

            fun step(s: String) {
                log.append(s).append(10.toChar())
                Log.i("DOT", s)
            }

            val admin = adminComponent(context)

            try {
                step("目标: " + target.flattenToShortString())
                step("当前所有者: " + admin.flattenToShortString())

                // ---------- ① 先试 transferOwnership ----------
                step("尝试 transferOwnership ...")
                var transferred = false
                try {
                    val bundle = android.os.PersistableBundle()
                    dpm.transferOwnershipForProject(admin, target, bundle)
                    transferred = true
                    step("✓ transferOwnership 成功")
                } catch (e: Throwable) {
                    val c = if (e is java.lang.reflect.InvocationTargetException)
                        (e.targetException ?: e) else e
                    step("✗ transferOwnership 失败: " + c.javaClass.simpleName + ": " + c.message)
                    step("  → 回退到 root 方式")
                }

                // ---------- ② Root 强设 ----------
                if (!transferred) {
                    val userId = android.os.Process.myUid() / 100000
                    step("userId = " + userId)

                    val flat = target.flattenToString()

                    step("dpm set-active-admin " + flat)
                    val r1 = execPrivileged(context, "dpm set-active-admin " + flat)
                    r1.lines().filter { it.isNotBlank() }.forEach { step("  " + it) }

                    step("清除本应用 owner ...")
                    val r2 = execPrivileged(context, "dpm remove-active-admin " + admin.flattenToString())
                    r2.lines().filter { it.isNotBlank() }.forEach { step("  " + it) }

                    step("dpm set-device-owner " + flat)
                    val r3 = execPrivileged(context, "dpm set-device-owner " + flat)
                    r3.lines().filter { it.isNotBlank() }.forEach { step("  " + it) }

                    if (r3.contains("Success")) {
                        transferred = true
                        step("✓ 已通过 root 设为新所有者")
                    } else {
                        step("⚠ 设置失败，尝试恢复")
                        execPrivileged(context, "dpm set-device-owner " + admin.flattenToString())
                        throw IllegalStateException(
                            r3.trim().lines().lastOrNull() ?: "未知错误"
                        )
                    }
                }

                if (transferred) {
                    ok = true
                    msg = "已交给 " + target.packageName
                }
            } catch (e: Throwable) {
                msg = e.javaClass.simpleName + ": " + e.message.orEmpty()
                step("✗ " + e.javaClass.name + ": " + e.message)
            }

            Log.i("DOT", "==== transfer end ok=" + ok + " ====")

            withContext(Dispatchers.Main) {
                transferring = false
                showTransferPicker = false
                transferResult = TransferResult(ok, msg, log.toString())
                if (ok) onOwnerChanged(false)
            }
        }
    }

    fun deactivateDO() {
        try {
            // 先尝试解除设备所有者；不是设备所有者时会抛异常，再退回资料所有者
            var done = false
            try {
                val method = dpm.javaClass.getMethod("clearDeviceOwnerApp", String::class.java)
                method.invoke(dpm, context.packageName)
                done = true
            } catch (e: Exception) {
                // 忽略，继续试资料所有者
            }
            if (!done) {
                try {
                    val method = dpm.javaClass.getMethod("clearProfileOwner", ComponentName::class.java)
                    method.invoke(dpm, adminComponent(context))
                    done = true
                } catch (e: Exception) {
                    // 都失败，抛给外层
                }
            }
            if (done) {
                blockers = emptyList()
                rawOutputs = emptyList()
                isError = false
                toastMsg = "已关闭设备所有者。"
                onOwnerChanged(false)
                Toast.makeText(context, "已关闭设备所有者", Toast.LENGTH_SHORT).show()
            } else {
                toastMsg = "关闭失败：当前不是所有者"
                isError = true
            }
        } catch (e: Exception) {
            toastMsg = "关闭失败: " + e.message
            isError = true
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ---------- 顶栏：标题 + 转让/关闭入口 ----------
        item {
            DoTopBar(
                isOwner = isOwner,
                onTransfer = { showTransferPicker = true },
                onClose = { deactivateDO() }
            )
        }

        // ---------- 主卡片：唯一的主角 ----------
        item {
            DoHeroCard(
                isOwner = isOwner,
                isBusy = isLoading || transferring,
                phaseText = phaseText,
                subtitle = subtitle,
                adminComponent = adminComp,
                protectCount = protectCount,
                onPrimaryAction = {
                    if (isOwner) deactivateDO() else activateDO()
                }
            )
        }

        // ---------- 提示信息 ----------
        if (toastMsg != null) {
            item {
                Surface(
                    color = if (isError) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            if (isError) Icons.Default.Error else Icons.Default.CheckCircle,
                            null,
                            tint = if (isError) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            toastMsg.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // ---------- 阻碍项：只在激活失败后出现 ----------
        if (blockers.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "发现 " + blockers.size + " 个问题",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            if (isLoading) return@TextButton
                            isLoading = true
                            scope.launch {
                                val found = runEnvCheck()
                                blockers = found
                                isLoading = false
                                isError = found.isNotEmpty()
                                toastMsg = if (found.isEmpty()) "环境检查通过，可以再次尝试激活。"
                                else "仍有 " + found.size + " 个问题待处理。"
                            }
                        }
                    ) {
                        Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("重新检查")
                    }
                }
            }

            items(blockers, key = { it.title }) { blocker ->
                val raw = rawOutputs.firstOrNull { it.title == rawTitleFor(blocker.type) }
                var showRaw by remember(blocker.title) { mutableStateOf(false) }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { showRaw = !showRaw },
                            onLongClick = { raw?.let { showRawDialog = it } }
                        )
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                when (blocker.type) {
                                    BlockerType.ACCOUNT -> Icons.Default.Person
                                    BlockerType.MULTI_USER -> Icons.Default.Group
                                    BlockerType.EXISTING_DO -> Icons.Default.Shield
                                    else -> Icons.Default.Build
                                },
                                null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                blocker.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                if (showRaw) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            blocker.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "解决办法",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            blocker.solution,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )

                        if (showRaw && raw != null) {
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider()
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    raw.content.ifBlank { "(空)" }.take(2000),
                                    modifier = Modifier
                                        .heightIn(max = 200.dp)
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp
                                )
                            }
                            Text(
                                "长按卡片可全屏查看",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // ---------- 能力说明 ----------
        item { SectionLabel("激活后可用") }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    CapabilityRow(
                        Icons.Default.VerifiedUser,
                        "全局防护策略",
                        "禁止恢复出厂、安全模式、USB 调试等"
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    CapabilityRow(
                        Icons.Default.CameraAlt,
                        "硬件与隐私",
                        "禁用摄像头、截屏、状态栏"
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    CapabilityRow(
                        Icons.Default.Apps,
                        "应用集中管理",
                        "挂起、隐藏、阻止卸载、清除数据"
                    )
                }
            }
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Default.Warning, null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "设备所有者拥有系统级权限，误操作可能导致设备无法正常使用。" +
                            "建议先熟悉各项策略后再开启，并保留一个可用的 rescue 通道。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }
    }

    // ---------- 弹窗 ----------
    if (showTransferPicker) {
        TransferPickerDialog(
            selfPackage = context.packageName,
            transferring = transferring,
            onDismiss = { showTransferPicker = false },
            onConfirm = { target -> transferOwnership(target) }
        )
    }

    transferResult?.let { res ->
        TransferResultDialog(res) { transferResult = null }
    }

    showRawDialog?.let { section ->
        RawOutputDialog(section) { showRawDialog = null }
    }
}

/**
 * 激活页顶栏。
 *
 * 与 ProtectTopBar 同构：左侧圆形图标 + 标题 + 版本小字，右侧紧凑入口。
 * 未激活时不显示转让/关闭，避免按钮抢主卡片的视觉焦点。
 */
@Composable
private fun DoTopBar(
    isOwner: Boolean,
    onTransfer: () -> Unit,
    onClose: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 0.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(cs.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "设备所有者",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "系统 DevicePolicyManager · 设备管理",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = cs.onSurfaceVariant
            )
        }

        if (isOwner) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TopAction(Icons.Default.SwapHoriz, "转让", false, onTransfer)
                TopAction(Icons.Default.Close, "关闭", false, onClose)
            }
        }
    }
}

/** 顶栏小圆按钮（本文件私有副本，避免与 ProtectTopBar 的 private 版本冲突） */
@Composable
private fun TopAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    dot: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Box {
            Icon(
                icon,
                contentDescription = label,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            if (dot) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(cs.error)
                )
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            color = cs.onSurfaceVariant
        )
    }
}


@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun CapabilityRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon, null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                desc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 原始输出分段 */
data class RawSection(
    val title: String,
    val command: String,
    val content: String
)

private fun rawTitleFor(type: BlockerType): String = when (type) {
    BlockerType.MULTI_USER -> "多用户检查"
    BlockerType.ACCOUNT -> "账户检查"
    BlockerType.EXISTING_DO -> "设备所有者"
    BlockerType.SYSTEM_ERROR -> "设备策略"
}

/**
 * 从 `dumpsys account` 里解析账户列表。
 *
 * 只认 `Account {name=xxx, type=yyy}` 这一种形式，并且跳过 name 为空或 null 的项。
 * 旧实现把三个命令的输出拼在一起全局匹配，还会把 `Accounts: 0` 这类统计行也算进去。
 */
internal fun parseAccounts(raw: String): List<Pair<String, String>> {
    if (raw.isBlank()) return emptyList()
    val result = mutableListOf<Pair<String, String>>()
    // Account {name=xx@gmail.com, type=com.google} 或 Account {name=.., type=.., ...}
    val regex = Regex("""Account\s*\{name=([^,}]+),\s*type=([^,}]+)""")
    regex.findAll(raw).forEach { m ->
        val name = m.groupValues[1].trim()
        val type = m.groupValues[2].trim()
        if (name.isNotEmpty() && name != "null" && type.isNotEmpty() && type != "null") {
            result += name to type
        }
    }
    return result.distinctBy { it.first }
}

/**
 * 从 `dpm list-owners` 解析设备所有者。
 *
 * 输出形如：
 *   无所有者 → `no owners`
 *   有所有者 → `User 0: admin=ComponentInfo{com.pkg/com.pkg.Admin}`
 * 只认 admin= 后面的组件，取包名部分返回。
 */
internal fun parseOwners(raw: String): String? {
    if (raw.isBlank()) return null
    val text = raw.trim()
    if (text.startsWith("no owners", ignoreCase = true)) return null

    // admin=ComponentInfo{pkg/class}
    Regex("""admin=ComponentInfo\{([^/}\s]+)""").find(text)?.let {
        return it.groupValues[1]
    }
    // admin=pkg/.Class 这种简写
    Regex("""admin=([A-Za-z][\w.]+)/""").find(text)?.let {
        return it.groupValues[1]
    }
    return null
}

/**
 * 从 `dumpsys device_policy` 里取设备所有者包名（备用方案）。
 *
 * 未激活时该命令**不会有** `Device Owner:` 行，只有 `Device Owner Type: -1`，
 * 所以这里必须要求行内出现 ComponentInfo，否则一律视为没有。
 */
internal fun parseDeviceOwner(raw: String): String? {
    if (raw.isBlank()) return null
    for (line in raw.lineSequence()) {
        val t = line.trim()
        if (!t.startsWith("Device Owner:")) continue
        val value = t.removePrefix("Device Owner:").trim()
        if (value.isEmpty() || value == "null") continue
        Regex("""ComponentInfo\{([^/}\s]+)""").find(value)?.let {
            return it.groupValues[1]
        }
    }
    return null
}

/**
 * 把 `dpm set-device-owner` 的输出翻译成可读原因。
 *
 * dpm 失败时通常抛一坨 Java 异常栈，直接显示对用户没意义。
 * 这里按已知的几种失败特征给出结论，同时保留原始输出的前几行便于排查。
 */
internal fun buildFailureMessage(raw: String?, component: String): String {
    val out = raw.orEmpty().trim()

    if (out.contains("SU_ERROR")) {
        return "激活失败：无法获取 Root 权限，且 Stellar 未连接。\n请确认 Root 授权正常，或先连接 Stellar。"
    }

    // 已有设备所有者（dpm 会抛 IllegalStateException / 提示 not allowed 或 already）
    val hasOtherDo = listOf(
        "already an owner", "already has a device owner", "device owner already",
        "Not allowed to set the device owner", "IllegalStateException"
    ).any { out.contains(it, ignoreCase = true) }

    if (hasOtherDo) {
        val who = Regex("""ComponentInfo\{([^/}]+)""").find(out)?.groupValues?.get(1)
        val whoText = if (!who.isNullOrBlank()) "\n当前所有者：$who" else ""
        return "激活失败：设备上已存在其他设备所有者。$whoText\n" +
            "需先在原管理器中关闭设备所有者，" +
            "或用 ADB 执行：\ndpm remove-active-admin <组件名>"
    }

    // 组件不合法（旧版本代码就是这么失败的）
    if (out.contains("Invalid component", ignoreCase = true) ||
        out.contains("IllegalArgumentException", ignoreCase = true)
    ) {
        return "激活失败：组件无效。\n" +
            "目标：$component\n" +
            "说明：该组件未在 AndroidManifest 中声明 BIND_DEVICE_ADMIN，" +
            "或类名写错。（Manifest 里正确的类是 mio.lock.kill.admin.DaReceiver）"
    }

    if (out.contains("accounts", ignoreCase = true)) {
        return "激活失败：设备上存在账户。\n下方已自动列出具体账户，展开卡片可查看原始信息。"
    }

    if (out.contains("user", ignoreCase = true) && !out.contains("userdata", ignoreCase = true)) {
        return "激活失败：存在多用户 / 分身空间，或设备设置未完成（未完成开机向导）。"
    }

    if (out.contains("Unknown admin", ignoreCase = true) ||
        out.contains("not an admin", ignoreCase = true)
    ) {
        return "激活失败：该组件尚未注册为设备管理器。\n请先执行：\ndpm set-active-admin $component"
    }

    if (out.isBlank()) {
        return "激活失败：没有任何输出。\n可能 Root 授权被拒绝，或命令未被执行。"
    }

    // 兜底：保留前若干行原始输出，去掉冗长的 at xxx 栈帧
    val brief = out.lineSequence()
        .filterNot { it.trimStart().startsWith("at ") }
        .take(6)
        .joinToString("\n")
    return "激活失败。\n\n$brief"
}

/**
 * 激活前的选择框：选类型（设备所有者 / 资料所有者）和激活目标。
 *
 * 目标应用不需要手输包名 —— 自动扫描设备上**所有声明了 DeviceAdminReceiver
 * 的应用**（即 AndroidManifest 里带 BIND_DEVICE_ADMIN 的那种），
 * 只有这些才能被 dpm 设为所有者。
 *
 * 本应用排在第一位并标注「推荐」，其余按名称排序。
 */
@Composable
private fun ActivatePickerDialog(
    current: ActiveKind,
    selfPackage: String,
    onDismiss: () -> Unit,
    onConfirm: (ActiveKind, String) -> Unit
) {
    val context = LocalContext.current
    var kind by remember { mutableStateOf(current) }
    var targets by remember { mutableStateOf<List<AdminTarget>>(emptyList()) }
    var selectedPkg by remember { mutableStateOf(selfPackage) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val list = mutableListOf<AdminTarget>()

            /*
             * 扫描所有声明了 BIND_DEVICE_ADMIN 接收器的应用。
             *
             * 这里直接用 action 的字符串值而不是常量：
             * ACTION_ADD_DEVICE_ADMIN 在部分 android.jar 的静态字段里不可见，
             * 直接引用会报 Unresolved reference，字符串值与官方常量完全一致。
             */
            val intent = Intent("android.app.action.ADD_DEVICE_ADMIN")
            val receivers = pm.queryBroadcastReceivers(
                intent,
                PackageManager.GET_META_DATA or PackageManager.GET_RECEIVERS
            )
            for (ri in receivers) {
                val ai = ri.activityInfo?.applicationInfo ?: continue
                val pkg = ai.packageName
                if (list.any { it.packageName == pkg }) continue
                list += AdminTarget(
                    packageName = pkg,
                    label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(pkg),
                    isSelf = pkg == selfPackage,
                    icon = runCatching { ai.loadIcon(pm).toBitmap(96, 96) }.getOrNull()
                )
            }

            // 本应用必须始终在列表里（即使扫描没命中）
            if (list.none { it.isSelf }) {
                val ai = runCatching { pm.getApplicationInfo(selfPackage, 0) }.getOrNull()
                list += AdminTarget(
                    packageName = selfPackage,
                    label = ai?.let { runCatching { it.loadLabel(pm).toString() }.getOrNull() }
                        ?: "本应用",
                    isSelf = true,
                    icon = ai?.let { runCatching { it.loadIcon(pm).toBitmap(96, 96) }.getOrNull() }
                )
            }

            val sorted = list.sortedWith(
                compareByDescending<AdminTarget> { it.isSelf }.thenBy { it.label }
            )
            withContext(Dispatchers.Main) {
                targets = sorted
                if (sorted.none { it.packageName == selectedPkg }) {
                    selectedPkg = sorted.firstOrNull()?.packageName ?: selfPackage
                }
                loading = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Security, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("激活设备管理权限") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // ---------- 类型 ----------
                Text(
                    "激活类型",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ActiveKind.entries.forEach { k ->
                    val selected = kind == k
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { kind = k }
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected, onClick = { kind = k })
                            Spacer(Modifier.width(4.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    k.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    k.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                HorizontalDivider()
                Spacer(Modifier.height(6.dp))

                // ---------- 目标应用 ----------
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "激活到",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (!loading) {
                        Text(
                            "${targets.size} 个可选",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }

                if (loading) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                    }
                } else if (targets.isEmpty()) {
                    Text(
                        "没有找到声明了设备管理器的应用",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    targets.forEach { t ->
                        val selected = selectedPkg == t.packageName
                        Surface(
                            color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPkg = t.packageName }
                        ) {
                            Row(
                                Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (t.icon != null) {
                                        Image(
                                            bitmap = t.icon.asImageBitmap(),
                                            contentDescription = t.label,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    } else {
                                        Icon(
                                            Icons.Default.Security, null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            t.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (t.isSelf) {
                                            Spacer(Modifier.width(6.dp))
                                            Badge("推荐", MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Text(
                                        t.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                RadioButton(
                                    selected = selected,
                                    onClick = { selectedPkg = t.packageName }
                                )
                            }
                        }
                    }
                    Text(
                        "只列出声明了 BIND_DEVICE_ADMIN 的应用，其他应用无法被设为所有者。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(kind, selectedPkg) },
                enabled = !loading && selectedPkg.isNotBlank()
            ) {
                Text(if (kind == ActiveKind.DEVICE_OWNER) "设为设备所有者" else "设为资料所有者")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

/** 可被设为所有者的应用 */
private data class AdminTarget(
    val packageName: String,
    val label: String,
    val isSelf: Boolean,
    val icon: android.graphics.Bitmap?
)
/**
 * 转让设备所有者。
 *
 * 目标来自所有声明了 BIND_DEVICE_ADMIN 接收器的应用，
 * 已激活的排在前面；未激活的置灰，需先在系统设置中激活才能接收。
 */
@Composable
private fun TransferPickerDialog(
    selfPackage: String,
    transferring: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (ComponentName) -> Unit
) {
    val context = LocalContext.current
    var targets by remember { mutableStateOf<List<TransferTarget>>(emptyList()) }
    var selected by remember { mutableStateOf<TransferTarget?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
                as DevicePolicyManager
            val pm = context.packageManager

            /*
             * 用 queryBroadcastReceivers 查
             * DEVICE_ADMIN_ENABLED 广播，再用 DeviceAdminInfo 解析每个接收器。
             * DeviceAdminInfo 会读 device_admin XML，能直接判断是否可见。
             */
            val flags = PackageManager.GET_META_DATA
            val found = mutableListOf<TransferTarget>()

            pm.queryBroadcastReceivers(
                Intent(android.app.admin.DeviceAdminReceiver.ACTION_DEVICE_ADMIN_ENABLED),
                flags
            ).forEach { ri ->
                val comp = ri?.activityInfo?.let {
                    ComponentName(it.packageName, it.name)
                } ?: return@forEach

                if (comp.packageName == selfPackage) return@forEach

                val ai = ri.activityInfo.applicationInfo ?: return@forEach

                // DeviceAdminInfo 同时完成 XML 解析与可见性判断
                val adminInfo = try {
                    android.app.admin.DeviceAdminInfo(context, ri)
                } catch (e: Exception) {
                    return@forEach
                }
                if (!adminInfo.isVisible) return@forEach

                val isActive = dpm.activeAdmins?.any {
                    it.packageName == comp.packageName && it.className == comp.className
                } == true
                val supportsTransfer = runCatching {
                    adminInfo.supportsTransferOwnership()
                }.getOrDefault(false)

                found += TransferTarget(
                    component = comp,
                    label = runCatching { adminInfo.loadLabel(pm).toString() }
                        .getOrDefault(comp.packageName),
                    packageName = comp.packageName,
                    isActive = isActive,
                    usable = true,
                    unusableReason = if (supportsTransfer) ""
                    else "不支持直接转让，将使用 root 方式",
                    icon = runCatching { adminInfo.loadIcon(pm)?.toBitmap(96, 96) }.getOrNull()
                )
            }

            // 已激活的排前面
            val sorted = found.sortedWith(
                compareByDescending<TransferTarget> { it.isActive }.thenBy { it.label }
            )
            withContext(Dispatchers.Main) {
                targets = sorted
                selected = sorted.firstOrNull { it.isActive } ?: sorted.firstOrNull()
                loading = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.SwapHoriz, null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = { Text("转让设备所有者") },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Default.Warning, null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "转让后本应用立即失去所有者身份，权限全部失效，且无法自行收回。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                Text(
                    "目标应用无需预先激活设备管理器，转让时会自动为其激活。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (loading) {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    }
                } else if (targets.isEmpty()) {
                    Text(
                        "没有找到可接收的应用",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "共 ${targets.size} 个可接收应用",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(
                        Modifier.heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(targets, key = { it.packageName }) { t ->
                            TransferTargetRow(
                                target = t,
                                selected = selected?.packageName == t.packageName,
                                onClick = { selected = t }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { selected?.let { onConfirm(it.component) } },
                enabled = !loading && !transferring && selected != null && targets.isNotEmpty(),
                shape = MaterialTheme.shapes.large
            ) {
                if (transferring) {
                    CircularProgressIndicator(
                        Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("转让中")
                } else {
                    Text("确认转让")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !transferring) { Text("取消") }
        }
    )
}


/** 转让目标行：MD3 Surface + RadioButton，未激活的目标置灰并提示先激活 */
@Composable
private fun TransferTargetRow(
    target: TransferTarget,
    selected: Boolean,
    onClick: () -> Unit
) {
    val container = when {
        selected -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    Surface(
        onClick = onClick,
        color = container,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (target.icon != null) {
                    Image(
                        bitmap = target.icon.asImageBitmap(),
                        contentDescription = target.label,
                        modifier = Modifier.size(40.dp)
                    )
                } else {
                    Icon(
                        Icons.Default.Security, null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    target.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    when {
                        !target.usable -> target.unusableReason
                        target.isActive -> target.packageName
                        else -> target.packageName + " · 转让时自动激活"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (target.usable) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            RadioButton(
                selected = selected,
                onClick = onClick,
                enabled = target.usable
            )
        }
    }
}


/** 转让结果 */
private data class TransferResult(
    val ok: Boolean,
    val message: String,
    val detail: String
)

/**
 * 转让结果详情弹窗。
 *
 * 失败时把每一步的执行记录完整展示出来，支持滚动与一键复制，
 * 避免 Toast 一闪而过看不到内容。
 */
@Composable
private fun TransferResultDialog(
    result: TransferResult,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                if (result.ok) Icons.Default.CheckCircle else Icons.Default.Error,
                null,
                tint = if (result.ok) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(if (result.ok) "转让成功" else "转让失败")
        },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    result.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (result.ok) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.error
                )
                if (result.detail.isNotBlank()) {
                    Text(
                        "执行记录",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LazyColumn(
                            Modifier
                                .heightIn(max = 300.dp)
                                .padding(10.dp)
                        ) {
                            val lines = result.detail.trimEnd().lines()
                            items(lines.size) { i ->
                                Text(
                                    lines[i].ifEmpty { " " },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
        dismissButton = {
            TextButton(onClick = {
                val clip = android.content.ClipboardManager::class.java.let {
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                }
                clip.setPrimaryClip(
                    android.content.ClipData.newPlainText(
                        "transfer",
                        result.message + "\n---\n" + result.detail
                    )
                )
                Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
            }) { Text("复制") }
        }
    )
}
/** 转让目标 */
private data class TransferTarget(
    val component: ComponentName,
    val label: String,
    val packageName: String,
    val isActive: Boolean,
    /** 是否满足接收所有者的全部条件（exported + device_admin meta） */
    val usable: Boolean,
    /** 不可用的原因，可用时为空 */
    val unusableReason: String,
    val icon: android.graphics.Bitmap?
)
@Composable
private fun RawOutputDialog(section: RawSection, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(section.title) },
        text = {
            Column(Modifier.heightIn(max = 480.dp)) {
                Text(
                    "$ ${section.command}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LazyColumn(Modifier.padding(10.dp)) {
                        val lines = section.content.ifBlank { "(无输出)" }.lines()
                        items(lines.size) { i ->
                            Text(
                                lines[i].ifEmpty { " " },
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}
@Composable
fun DOAboutTab() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    "设备所有者",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "本页能力全部来自 Android 系统 DevicePolicyManager，" +
                        "管理员组件为本应用自有的 mio.lock.kill.admin.DaReceiver。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text("实现方式", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        AboutBullet("设备所有者", "通过 ADB / Stellar 特权通道执行 dpm 命令完成激活与转让")
        AboutBullet("设备管理员", "DaReceiver 继承系统 DeviceAdminReceiver，不实现任何第三方接口")
        AboutBullet("应用隐藏", "设备所有者下调用 setApplicationHidden，未激活时回落 pm disable-user")
        AboutBullet("无外部协议", "不提供、也不依赖任何跨应用权限分发协议，第三方应用无法调用本应用特权")

        Spacer(Modifier.height(20.dp))
        Text("项目许可", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "当前版本以 Apache-2.0 授权，依赖 Stellar（MPL-2.0）与 MioKPM（GPL-3.0）。" +
                        "早期版本内置的 Dhizuku 权限框架（GPL-3.0）已完整删除，" +
                        "本应用不再包含其服务端、Provider 与官方源码。",
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 21.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("协议与开源", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        mio.lock.kill.ui.common.legal.LegalEntriesWithDialog()

        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun AboutBullet(title: String, body: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 执行一条需要特权身份的 shell 命令。
 *
 * 优先走内置 adb（AdbClient，无线调试端口），失败再退回 su。
 * 内置 adb 走的是 adb 协议，不依赖 root 授权弹窗，某些 ROM 上更稳定。
 */
suspend fun execPrivileged(
    context: android.content.Context,
    cmd: String
): String = withContext(Dispatchers.IO) {
    // ① 内置 adb
    val viaAdb = runCatching {
        val prefs = context.getSharedPreferences("adb", Context.MODE_PRIVATE)
        val key = roro.stellar.manager.adb.AdbKey(
            roro.stellar.manager.adb.PreferenceAdbKeyStore(prefs),
            "stellar"
        )
        val out = StringBuilder()
        var ok = false
        roro.stellar.manager.adb.AdbClient("127.0.0.1", findAdbPort(), key).use { client ->
            client.connect()
            client.shellCommand(cmd) { bytes ->
                out.append(String(bytes))
            }
            ok = true
        }
        if (ok) out.toString().trim() else null
    }.getOrNull()

    if (!viaAdb.isNullOrBlank()) return@withContext viaAdb

    // ② 退回 su
    runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
        val out = p.inputStream.bufferedReader().use { it.readText() }
        p.waitFor()
        out.trim()
    }.getOrElse { "exec error: ${it.message}" }
}

/** 找本机 adbd 的监听端口：优先无线调试端口，否则用 5555 */
fun findAdbPort(): Int {
    // service.adb.tcp.port 是 root 手动起的 adbd 端口
    val direct = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("getprop", "service.adb.tcp.port"))
        p.inputStream.bufferedReader().use { it.readText() }.trim().toIntOrNull()
    }.getOrNull()
    if (direct != null && direct > 0) return direct

    // 无线调试端口存在 secure 设置里
    return 5555
}

/** transferOwnership 的兼容封装：不同版本参数类型不同，逐个尝试 */
fun DevicePolicyManager.transferOwnershipForProject(
    admin: ComponentName,
    target: ComponentName,
    extras: android.os.PersistableBundle?
) {
    val cls = this::class.java
    // 标准公开签名
    runCatching {
        cls.getMethod(
            "transferOwnership",
            ComponentName::class.java,
            ComponentName::class.java,
            android.os.PersistableBundle::class.java
        ).invoke(this, admin, target, extras)
        return
    }
    // 旧版本：第三个参数可能可空
    runCatching {
        cls.getDeclaredMethod(
            "transferOwnership",
            ComponentName::class.java,
            ComponentName::class.java,
            android.os.PersistableBundle::class.java
        ).also { it.isAccessible = true }.invoke(this, admin, target, extras)
        return
    }
    throw NoSuchMethodException("transferOwnership 不可用")
}

/** 小徽标（本文件内使用，避免与 material3.Badge(Modifier, ...) 签名冲突） */
@Composable
private fun Badge(text: String, color: androidx.compose.ui.graphics.Color) {
    Surface(color = color, shape = RoundedCornerShape(6.dp)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold
        )
    }
}
