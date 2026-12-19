package mio.lock.kill.ui.md3.page.toolbox

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector

enum class ToolColorType {
    RED, PINK, PURPLE, DEEP_PURPLE, INDIGO, BLUE,
    LIGHT_BLUE, CYAN, TEAL, GREEN, AMBER, ORANGE
}

data class ToolItem(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val colorType: ToolColorType,
    val onClick: () -> Unit,
    /** 可选副标题，用于特别推荐的条目 */
    val subtitle: String? = null,
    /** 可选署名/来源说明 */
    val credit: String? = null,
    /** true 时用更醒目的宽卡片展示（独占一行，不走四宫格） */
    val featured: Boolean = false
)

data class ToolGroup(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val items: MutableList<ToolItem> = mutableListOf(),
    /** 若不为空，分组头改用该 drawable 资源显示（优先于 icon） */
    val drawableRes: Int? = null
)

object ToolRegistry {
    private val groups = LinkedHashMap<String, ToolGroup>()

    // 供 ProtectScreen 跨页面拉起 Shizuku
    var requestOpenShizuku by mutableStateOf(false)

    var onOpenKpm: (() -> Unit)? = null
    var onOpenShizuku: (() -> Unit)? = null
    var onOpenDeviceOwner: (() -> Unit)? = null
    var onOpenOcTool: (() -> Unit)? = null
    var onOpenIapp: (() -> Unit)? = null
    var onOpenNcm: (() -> Unit)? = null

    /** 快捷方式启动时携带的工具 id，由工具页消费后清空 */
    var pendingToolId by mutableStateOf<String?>(null)

    /** 按 id 打开对应工具（用于桌面快捷方式直达） */
    fun openTool(id: String) {
        when (id) {
            "kpm" -> onOpenKpm?.invoke()
            "shizuku" -> onOpenShizuku?.invoke()
            "do" -> onOpenDeviceOwner?.invoke()
            "ooc" -> onOpenOcTool?.invoke()
            "iapp" -> onOpenIapp?.invoke()
            "ncmdump" -> onOpenNcm?.invoke()
        }
    }

    fun findTool(id: String): ToolItem? =
        groups.values.flatMap { it.items }.firstOrNull { it.id == id }

    fun registerGroup(
        id: String,
        title: String,
        icon: ImageVector,
        drawableRes: Int? = null
    ) {
        if (!groups.containsKey(id)) {
            groups[id] = ToolGroup(id, title, icon, drawableRes = drawableRes)
        }
    }

    fun registerTool(groupId: String, tool: ToolItem) {
        groups[groupId]?.items?.add(tool)
    }

    fun getAllGroups(): List<ToolGroup> = groups.values.toList()

    fun initDefaultTools() {
        if (groups.isNotEmpty()) return

        // ★ OC Tool 独立成组，排在「系统防护」之前
        registerGroup(
            id = "oc_tool",
            title = "OC Tool",
            icon = Icons.Filled.Extension,
            drawableRes = mio.lock.kill.R.drawable.oc
        )

        registerTool("oc_tool", ToolItem(
            id = "ooc",
            title = "OC Box",
            icon = Icons.Filled.Extension,
            colorType = ToolColorType.PURPLE,
            onClick = { onOpenOcTool?.invoke() },
            subtitle = "合作工具 · 点击安装或启动",
            credit = "由 枕梦栖渊 提供，并协助完善 KPM 防护、ADB 接管等 C/C++ 功能",
            featured = true
        ))

        registerGroup("sys_protect", "系统防护", Icons.Filled.Security)
        registerTool("sys_protect", ToolItem(
            id = "kpm",
            title = "KPM 内核",
            icon = Icons.Filled.Memory,
            colorType = ToolColorType.BLUE,
            onClick = { onOpenKpm?.invoke() }
        ))

        registerTool("sys_protect", ToolItem(
            id = "shizuku",
            title = "Shizuku",
            icon = Icons.Filled.Adb,
            colorType = ToolColorType.GREEN,
            onClick = { onOpenShizuku?.invoke() }
        ))

        registerTool("sys_protect", ToolItem(
            id = "do",
            title = "设备所有者",
            icon = Icons.Filled.AdminPanelSettings,
            colorType = ToolColorType.ORANGE,
            onClick = { onOpenDeviceOwner?.invoke() }
        ))

        // ★ iApp 栏目：排在系统防护之后，与防护一致用普通四宫格圆形图标，
        //   方便后续继续往这个分组里添加更多功能
        registerGroup("iapp", "iApp", Icons.Filled.Code)

        registerTool("iapp", ToolItem(
            id = "iapp",
            title = "静态解密",
            icon = Icons.Filled.Code,
            colorType = ToolColorType.CYAN,
            onClick = { onOpenIapp?.invoke() }
        ))

        // ★ 格式转换分组
        registerGroup("convert", "格式转换", Icons.Filled.SwapHoriz)

        registerTool("convert", ToolItem(
            id = "ncmdump",
            title = "NCM 转换",
            icon = Icons.Filled.MusicNote,
            colorType = ToolColorType.PINK,
            onClick = { onOpenNcm?.invoke() }
        ))

    }
}
