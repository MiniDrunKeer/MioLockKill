package mio.lock.kill.ui.common.legal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** 协议文档类型 */
enum class LegalDoc(val title: String, val subtitle: String) {
    USER_AGREEMENT("用户协议", "使用本应用前请先阅读"),
    PRIVACY("隐私政策", "本应用如何处理您的数据"),
    OPEN_SOURCE("开源许可", "第三方组件与许可声明")
}

/**
 * 协议阅读页。
 *
 * 三种文档共用同一套排版：顶部主色标题卡 + 分条卡片 + 底部提示。
 * 开源许可页额外渲染「组件许可一览」区块。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalDocScreen(
    doc: LegalDoc,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(doc.title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp, end = 16.dp, bottom = 40.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { HeroCard(doc) }

            when (doc) {
                LegalDoc.USER_AGREEMENT -> {
                    item { LegalTexts.SectionHeader("条款正文") }
                    items(LegalTexts.userAgreementSections) { s ->
                        LegalTexts.Paragraph(s.first, s.second)
                    }
                    item { TipCard("继续使用本应用即表示您已阅读并同意上述条款。") }
                }

                LegalDoc.PRIVACY -> {
                    item { LegalTexts.SectionHeader("政策正文") }
                    items(LegalTexts.privacySections) { s ->
                        LegalTexts.Paragraph(s.first, s.second)
                    }
                    item { TipCard("本政策遵循最小必要原则，不会收集与服务无关的个人信息。") }
                }

                LegalDoc.OPEN_SOURCE -> {
                    item { LegalTexts.SectionHeader("组件许可一览") }
                    items(LegalTexts.openSourceRows) { row ->
                        LicenseCard(row, onOpenUrl)
                    }

                    item { LegalTexts.SectionHeader("许可说明") }
                    items(LegalTexts.openSourceSections) { s ->
                        LegalTexts.Paragraph(s.first, s.second)
                    }

                    item {
                        TipCard(
                            "MioKPM 内核模块的 GPL-3.0 对应源码见上方地址。"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(doc: LegalDoc) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                doc.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.height(6.dp))
            Text(
                doc.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    LegalTexts.openSourceIcon,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    LegalTexts.APP_NAME,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun LicenseCard(row: LegalTexts.LicenseRow, onOpenUrl: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        row.license,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                row.note,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val url = row.url
            if (url != null) {
                TextButton(
                    onClick = { onOpenUrl(url) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                ) {
                    Icon(Icons.Filled.OpenInNew, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(url, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun RemovedCard(rows: List<LegalTexts.LicenseRow>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.padding(vertical = 4.dp)) {
            rows.forEachIndexed { index, row ->
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(
                        row.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        row.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (index != rows.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TipCard(text: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                LegalTexts.privacyIcon,
                null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 协议阅读页的全屏弹窗载体，供各页面直接调用。
 */
@Composable
fun LegalDocDialog(doc: LegalDoc, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(0.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            LegalDocScreen(
                doc = doc,
                onBack = onDismiss,
                onOpenUrl = { url ->
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(url)
                            )
                        )
                    }
                }
            )
        }
    }
}

/**
 * 协议入口三件套（用户协议 / 隐私政策 / 开源许可）+ 弹窗。
 */
@Composable
fun LegalEntriesWithDialog(modifier: Modifier = Modifier) {
    var current by remember { mutableStateOf<LegalDoc?>(null) }
    Column(modifier) {
        EntryRow(
            icon = Icons.Outlined.Gavel,
            title = "用户协议",
            summary = "使用本应用前请先阅读",
            onClick = { current = LegalDoc.USER_AGREEMENT }
        )
        Spacer(Modifier.height(1.dp))
        EntryRow(
            icon = Icons.Outlined.PrivacyTip,
            title = "隐私政策",
            summary = "本应用如何处理您的数据",
            onClick = { current = LegalDoc.PRIVACY }
        )
        Spacer(Modifier.height(1.dp))
        EntryRow(
            icon = Icons.Outlined.Workspaces,
            title = "开源许可",
            summary = "Apache-2.0 · MPL-2.0 · MioKPM",
            onClick = { current = LegalDoc.OPEN_SOURCE }
        )
    }
    current?.let { doc ->
        LegalDocDialog(doc = doc, onDismiss = { current = null })
    }
}

@Composable
private fun EntryRow(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(
                    summary,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Filled.ChevronRight,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
