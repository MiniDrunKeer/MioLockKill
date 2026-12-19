package mio.lock.kill.ui.md3.page.toolbox

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

@Composable
fun ToolboxScreen(
    onOpenKpm: () -> Unit,
    onOpenShizuku: () -> Unit,
    onOpenDeviceOwner: () -> Unit,
    onOpenIapp: () -> Unit = {},
    onOpenNcm: () -> Unit = {},
    onToast: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val groups = ToolRegistry.getAllGroups()

    // 订阅收藏/最近使用变化
    val version = ToolboxPrefs.favoritesVersion

    var showSettings by remember { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<ToolItem?>(null) }
    var showOcDialog by remember { mutableStateOf(false) }

    val defaultExpanded = remember(groups) {
        setOfNotNull(groups.firstOrNull()?.id)
    }
    var expandedGroups by remember { mutableStateOf(defaultExpanded) }
    var favoritesExpanded by remember { mutableStateOf(true) }
    var recentExpanded by remember { mutableStateOf(true) }

    // 打开一个工具：记录最近使用 + 路由
    fun openTool(id: String) {
        ToolboxPrefs.recordUsage(context, id)
        when (id) {
            "kpm" -> onOpenKpm()
            "shizuku" -> onOpenShizuku()
            "do" -> onOpenDeviceOwner()
            "ooc" -> {
                // 已安装就直接拉起 OC Box，否则弹出下载/安装界面
                if (OcToolManager.isInstalled(context)) {
                    if (!OcToolManager.launch(context)) {
                        onToast("无法启动 OC Box，请确认它已正常启用")
                    }
                } else {
                    showOcDialog = true
                }
            }
            "iapp" -> onOpenIapp()
            "ncmdump" -> onOpenNcm()
        }
    }

    // 全量工具索引，供收藏/最近使用按 id 反查
    val allTools: Map<String, ToolItem> = remember(groups) {
        groups.flatMap { it.items }.associateBy { it.id }
    }

    /*
     * 桌面快捷方式直达。
     *
     * 这里的 LaunchedEffect 在 ToolboxScreen 组合完成、onOpenKpm 等回调已绑定之后
     * 才执行，因此能保证工具动作真的被触发。放在 MainScaffold 外层会因回调尚未绑定
     * 而什么都不发生，表现为“只打开了软件、没跳到对应界面”。
     */
    LaunchedEffect(Unit) {
        val id = ToolRegistry.pendingToolId ?: return@LaunchedEffect
        ToolRegistry.pendingToolId = null
        // 等界面稳定，避免与首帧动画抢时序
        kotlinx.coroutines.delay(120)
        openTool(id)
    }

    // 收藏列表：按收藏顺序，过滤掉已不存在的工具
    val favoriteItems = remember(version, groups) {
        ToolboxPrefs.favorites.mapNotNull { allTools[it] }
    }

    // 最近使用：按使用顺序
    val recentItems = remember(version, groups) {
        ToolboxPrefs.recent.mapNotNull { allTools[it] }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        // ---------- 标题栏 + 设置入口 ----------
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "工具箱",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showSettings = true }) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "工具箱设置",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // ---------- 收藏（有才显示） ----------
        if (ToolboxPrefs.showFavorites && favoriteItems.isNotEmpty()) {
            item {
                SpecialGroupCard(
                    title = "收藏",
                    icon = Icons.Default.Star,
                    items = favoriteItems,
                    isExpanded = favoritesExpanded,
                    onToggle = { favoritesExpanded = !favoritesExpanded },
                    onItemClick = { openTool(it.id) },
                    onItemLongClick = { actionTarget = it },
                    favoriteIds = ToolboxPrefs.favorites.toSet()
                )
            }
        }

        // ---------- 最近使用（有才显示） ----------
        if (ToolboxPrefs.showRecent && recentItems.isNotEmpty()) {
            item {
                SpecialGroupCard(
                    title = "最近使用",
                    icon = Icons.Default.History,
                    items = recentItems,
                    isExpanded = recentExpanded,
                    onToggle = { recentExpanded = !recentExpanded },
                    onItemClick = { openTool(it.id) },
                    onItemLongClick = { actionTarget = it },
                    favoriteIds = ToolboxPrefs.favorites.toSet()
                )
            }
        }

        // ---------- 普通分组 ----------
        items(groups.size) { index ->
            val group = groups[index]
            val isExpanded = expandedGroups.contains(group.id)

            ExpandableGroupCard(
                group = group,
                isExpanded = isExpanded,
                onToggle = {
                    expandedGroups = if (isExpanded) expandedGroups - group.id else expandedGroups + group.id
                },
                onItemClick = { item -> openTool(item.id) },
                onItemLongClick = { item -> actionTarget = item },
                favoriteIds = ToolboxPrefs.favorites.toSet()
            )
        }
    }

    if (showSettings) {
        ToolboxSettingsDialog(onDismiss = { showSettings = false })
    }

    actionTarget?.let { target ->
        ToolActionSheet(
            item = target,
            onDismiss = { actionTarget = null },
            onToast = onToast
        )
    }

    if (showOcDialog) {
        OcToolDialog(
            onDismiss = { showOcDialog = false },
            onToast = onToast
        )
    }
}

/** 收藏 / 最近使用 专用卡片：结构与普通分组一致，但数据来自独立列表 */
@Composable
private fun SpecialGroupCard(
    title: String,
    icon: ImageVector,
    items: List<ToolItem>,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onItemClick: (ToolItem) -> Unit,
    onItemLongClick: (ToolItem) -> Unit,
    favoriteIds: Set<String>
) {
    GroupCardShell(
        title = title,
        icon = icon,
        count = items.size,
        isExpanded = isExpanded,
        onToggle = onToggle,
        items = items,
        onItemClick = onItemClick,
        onItemLongClick = onItemLongClick,
        favoriteIds = favoriteIds
    )
}

@Composable
private fun GroupCardShell(
    title: String,
    icon: ImageVector,
    count: Int,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    items: List<ToolItem>,
    onItemClick: (ToolItem) -> Unit,
    onItemLongClick: (ToolItem) -> Unit,
    favoriteIds: Set<String>,
    groupDrawableRes: Int? = null
) {
    val rotation by animateFloatAsState(if (isExpanded) 180f else 0f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = onToggle, onLongClick = {})
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    val res = groupDrawableRes
                    if (res != null && res != 0) {
                        Icon(
                            painter = androidx.compose.ui.res.painterResource(res),
                            contentDescription = title,
                            tint = androidx.compose.ui.graphics.Color.Unspecified,
                            modifier = Modifier.size(40.dp).clip(CircleShape)
                        )
                    } else {
                        Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "展开/折叠",
                    modifier = Modifier.rotate(rotation)
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // featured 项独占整行，普通项按四宫格排列
                        val featuredItems = items.filter { it.featured }
                        val gridItems = items.filterNot { it.featured }

                        featuredItems.forEach { item ->
                            ToolFeaturedCard(
                                item = item,
                                isFavorite = favoriteIds.contains(item.id),
                                onClick = { onItemClick(item) },
                                onLongClick = { onItemLongClick(item) }
                            )
                        }

                        for (row in gridItems.chunked(4)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                for (item in row) {
                                    ToolGridItem(
                                        item = item,
                                        modifier = Modifier.weight(1f),
                                        isFavorite = favoriteIds.contains(item.id),
                                        onClick = { onItemClick(item) },
                                        onLongClick = { onItemLongClick(item) }
                                    )
                                }
                                for (i in 0 until (4 - row.size)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 特别推荐的工具卡片：独占一行，带副标题与署名说明，
 * 视觉上比四宫格更强，用于区分合作/外部提供的工具。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ToolFeaturedCard(
    item: ToolItem,
    isFavorite: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val (bgColor, iconColor) = getToolColors(item.colorType)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            // 图标
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(bgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.title,
                    tint = iconColor,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (isFavorite) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Default.Star, "已收藏",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                item.subtitle?.let {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                item.credit?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExpandableGroupCard(
    group: ToolGroup,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onItemClick: (ToolItem) -> Unit,
    onItemLongClick: (ToolItem) -> Unit = {},
    favoriteIds: Set<String> = emptySet()
) {
    GroupCardShell(
        title = group.title,
        icon = group.icon,
        count = group.items.size,
        isExpanded = isExpanded,
        onToggle = onToggle,
        items = group.items,
        onItemClick = onItemClick,
        onItemLongClick = onItemLongClick,
        favoriteIds = favoriteIds,
        groupDrawableRes = group.drawableRes
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ToolGridItem(
    item: ToolItem,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val (bgColor, iconColor) = getToolColors(item.colorType)
    val pressSource = remember { MutableInteractionSource() }
    val pressed by pressSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = mio.lock.kill.ui.common.motion.MioMotion.press(),
        label = "toolPress"
    )

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .combinedClickable(
                interactionSource = pressSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(bgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.title,
                    tint = iconColor,
                    modifier = Modifier.size(26.dp)
                )
            }
            if (isFavorite) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Star, "已收藏",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun getToolColors(type: ToolColorType): Pair<Color, Color> {
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface

    val shift = when (type) {
        ToolColorType.RED -> -40
        ToolColorType.PINK -> -20
        ToolColorType.PURPLE -> 10
        ToolColorType.DEEP_PURPLE -> 20
        ToolColorType.INDIGO -> 30
        ToolColorType.BLUE -> 40
        ToolColorType.LIGHT_BLUE -> 50
        ToolColorType.CYAN -> 60
        ToolColorType.TEAL -> 70
        ToolColorType.GREEN -> 90
        ToolColorType.AMBER -> 120
        ToolColorType.ORANGE -> 140
    }

    val tintColor = lerp(
        primary,
        if (shift > 0) Color(0xFF00FF00) else Color(0xFFFF0000),
        abs(shift) / 200f
    )

    val bgColor = lerp(tintColor, surface, 0.82f)
    val iconColor = lerp(tintColor, Color.Black, 0.3f)

    return bgColor to iconColor
}
