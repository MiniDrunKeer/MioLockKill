package mio.lock.kill.core.virus

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.scan.MatchedVirus
import mio.lock.kill.ui.common.viewmodel.scan.ScanResult

/**
 * 病毒命中拦截页。
 *
 * Material 3 设计：
 *  - 顶部大号等级徽标，颜色随风险等级变化
 *  - 中部卡片列出应用信息、命中方式、提供者与介绍
 *  - 底部三个操作：冻结、卸载、稍后处理
 *
 * 颜色全部取自 MaterialTheme.colorScheme，跟随动态取色。
 */
class VirusAlertActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_NAME = "name"
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_LEVEL = "level"
        private const val EXTRA_DESC = "desc"
        private const val EXTRA_MATCH = "match"

        /** 主入口：直接传入完整结果，保留提供者等全部字段 */
        fun show(context: Context, result: ScanResult): Boolean {
            val overlayShown = runCatching {
                VirusAlertOverlay.show(context, result)
            }.getOrDefault(false)

            if (overlayShown) return true

            val intent = Intent(context, VirusAlertActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                putExtra(EXTRA_NAME, result.appName)
                putExtra(EXTRA_PKG, result.packageName)
                putExtra(EXTRA_LEVEL, result.level)
                putExtra(
                    EXTRA_DESC,
                    result.matchedViruses.firstOrNull()?.description ?: ""
                )
                putExtra(EXTRA_MATCH, result.matchedSummary)
            }

            val direct = runCatching { context.startActivity(intent) }.isSuccess
            if (direct) return true

            return runCatching {
                showFullScreenNotice(
                    context, intent, result.appName, result.packageName, result.level
                )
                true
            }.getOrDefault(false)
        }

        /** 兼容旧调用：只有字符串字段 */
        fun start(
            context: Context,
            appName: String,
            packageName: String,
            level: Int,
            description: String,
            matchType: String
        ): Boolean = show(
            context,
            ScanResult(
                packageName = packageName,
                appName = appName,
                level = level,
                isConfirmedVirus = level >= 4,
                matchedViruses = listOf(
                    MatchedVirus(
                        virusName = appName.ifBlank { packageName },
                        description = description,
                        authorQq = "",
                        level = level
                    )
                )
            )
        )

        /** 后台受限时用全屏 Intent 通知拉起页面 */
        private fun showFullScreenNotice(
            context: Context,
            intent: Intent,
            appName: String,
            packageName: String,
            level: Int
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = "mio_virus_alert"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (nm.getNotificationChannel(channelId) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            channelId,
                            "病毒告警",
                            NotificationManager.IMPORTANCE_HIGH
                        ).apply { description = "发现风险应用时提醒" }
                    )
                }
            }

            val pending = PendingIntent.getActivity(
                context,
                packageName.hashCode(),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(context, channelId)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(context)
            }

            val n = builder
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(
                    (if (level >= 4) "发现高风险应用：" else "发现可疑应用：") + appName
                )
                .setContentText(packageName)
                .setPriority(Notification.PRIORITY_HIGH)
                .setCategory(Notification.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, true)
                .build()

            nm.notify(packageName.hashCode(), n)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        val appName = intent.getStringExtra(EXTRA_NAME) ?: ""
        val pkg = intent.getStringExtra(EXTRA_PKG) ?: ""
        val level = intent.getIntExtra(EXTRA_LEVEL, 3)
        val desc = intent.getStringExtra(EXTRA_DESC) ?: ""
        val match = intent.getStringExtra(EXTRA_MATCH) ?: ""

        setContent {
            val context = LocalContext.current
            val dark = isSystemInDarkTheme()
            val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (dark) darkColorScheme() else lightColorScheme()
            }

            MaterialTheme(colorScheme = colorScheme) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    VirusAlertScreen(
                        appName = appName,
                        packageName = pkg,
                        level = level,
                        description = desc,
                        matchType = match,
                        onFreeze = {
                            VirusActions.freeze(this@VirusAlertActivity, pkg)
                            finish()
                        },
                        onUninstall = {
                            VirusActions.forceUninstall(this, pkg)
                            finish()
                        },
                        onDismiss = { finish() }
                    )
                }
            }
        }
    }
}

/**
 * 拦截页界面。
 *
 * 信息层级：等级 → 应用 → 命中详情 → 操作。
 */
@Composable
private fun VirusAlertScreen(
    appName: String,
    packageName: String,
    level: Int,
    description: String,
    matchType: String,
    onFreeze: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val tone = levelTone(level)
    val container = levelContainer(level)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        // 顶部等级图标
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(container),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = tone
            )
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = levelTitle(level),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = tone
        )

        Spacer(Modifier.height(6.dp))

        Text(
            text = "等级 " + level + " / 5",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(24.dp))

        // 应用信息卡
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(Modifier.padding(18.dp)) {
                Text(
                    text = appName.ifBlank { "未知应用" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (matchType.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "命中方式：" + matchType,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (description.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "病毒介绍",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tone
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // 操作按钮
        Button(
            onClick = onUninstall,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            )
        ) {
            Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("卸载该应用", fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = onFreeze,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("仅冻结")
        }

        Spacer(Modifier.height(10.dp))

        Button(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        ) {
            Text("稍后处理")
        }

        Spacer(Modifier.height(16.dp))
    }
}

/** 等级标题 */
private fun levelTitle(level: Int): String = when {
    level >= 5 -> "发现极高风险应用"
    level >= 4 -> "发现高风险应用"
    level >= 3 -> "发现中风险应用"
    level >= 2 -> "发现低风险应用"
    else -> "发现可疑应用"
}

/** 等级主色，取自主题角色 */
@Composable
private fun levelTone(level: Int) = when {
    level >= 5 -> MaterialTheme.colorScheme.error
    level >= 4 -> MaterialTheme.colorScheme.error
    level >= 3 -> MaterialTheme.colorScheme.tertiary
    level >= 2 -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.outline
}

/** 等级容器色 */
@Composable
private fun levelContainer(level: Int) = when {
    level >= 4 -> MaterialTheme.colorScheme.errorContainer
    level >= 3 -> MaterialTheme.colorScheme.tertiaryContainer
    level >= 2 -> MaterialTheme.colorScheme.primaryContainer
    else -> MaterialTheme.colorScheme.surfaceContainerHighest
}
