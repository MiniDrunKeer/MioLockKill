package mio.lock.kill.ui.common.legal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 协议与开源声明的统一数据源。
 *
 * 所有界面（设置页、设备所有者页、内核页、Stellar 页）都从这里取文案，
 * 避免同一份许可信息在多处各写一遍而产生「某个界面漏扣掉」的问题。
 *
 * 当前项目实际使用的许可：
 *  - 本项目原创代码：Apache-2.0
 *  - Stellar 5.x：MPL-2.0（未修改源文件，仅声明即可）
 *  - Miuix / Android Liquid Glass 衍生素材：Apache-2.0
 *  - 已移除：Dhizuku（GPL-3.0）、InstallerX Revived 界面组件（GPL-3.0-only）
 */
object LegalTexts {

    const val APP_NAME = "MioLockKill"

    const val MIO_KPM_URL = "https://github.com/MiniDrunKeer/MioKPM"

    /** 表格行：名称 / 许可 / 说明 */
    data class LicenseRow(
        val name: String,
        val license: String,
        val note: String,
        val url: String? = null
    )

    val openSourceRows: List<LicenseRow> = listOf(
        LicenseRow(
            name = "MioLockKill",
            license = "Apache-2.0",
            note = "本项目原创代码，另见仓库 LICENSES/Apache-2.0.txt"
        ),
        LicenseRow(
            name = "Stellar",
            license = "MPL-2.0",
            note = "以库形式使用，未修改其源文件；按要求保留声明并提供源码"
        ),
        LicenseRow(
            name = "Miuix KMP",
            license = "Apache-2.0",
            note = "界面基础组件与模糊效果库"
        ),
        LicenseRow(
            name = "Liquid Glass",
            license = "Apache-2.0",
            note = "液态玻璃材质原始实现，经 compose-miuix-ui 适配"
        ),
        LicenseRow(
            name = "MioKPM",
            license = "GPL-3.0",
            note = "内核级防格机模块，魔改自蓝昼 KPM；源码见下方地址",
            url = MIO_KPM_URL
        )
    )

    val removedRows: List<LicenseRow> = listOf(
        LicenseRow("Dhizuku", "已移除", "服务端、Provider、权限请求 Activity 与官方源码全部删除"),
        LicenseRow("InstallerX 界面组件", "已移除", "GPL-3.0 的拖拽动画与底部栏已删除，改为自研实现")
    )

    /** 开源许可正文（分条） */
    val openSourceSections: List<Pair<String, String>> = listOf(
        "项目许可" to
            "本项目原创部分以 Apache License 2.0 授权，可自由使用、修改与再分发，但需保留版权声明与许可副本。" +
            "个别文件若带有独立 SPDX 声明，以该文件声明为准。",
        "Stellar（MPL-2.0）" to
            "Stellar 采用 Mozilla Public License 2.0，属于文件级弱著佐权：本项目未修改其源文件，仅以依赖形式调用。" +
            "只要保留其版权与许可声明、并在分发时提供其源代码即可，该许可不会传染到本项目其它文件。",
        "MioKPM（GPL-3.0）" to
            "内核级防格机模块在 GPL-3.0 下使用，对应源码地址：" + MIO_KPM_URL +
            "。分发包含该模块的安装包时，需同时提供其完整对应源码。",
        "第三方依赖" to
            "Jetpack Compose、AndroidX、Koin、Room、BouncyCastle 等依赖均为 Apache-2.0 或同等宽松许可，" +
            "按各自许可使用；完整许可全文见仓库 LICENSES/ 目录。"
    )

    /** 用户协议（分条） */
    val userAgreementSections: List<Pair<String, String>> = listOf(
        "一、协议范围" to
            "本协议是您与本应用作者之间关于使用本应用的约定。安装、启动或使用本应用，" +
            "即视为您已阅读并同意本协议全部内容；若不同意，请停止使用并卸载。",
        "二、服务性质" to
            "本应用为本地工具软件，不提供账号体系、不收费，主要功能均在本机完成。" +
            "作者可随时调整功能或停止维护，无需事先通知。",
        "三、使用要求" to
            "您应仅在您拥有合法管理权限的设备上使用本应用。启用设备所有者、内核模块等高权限功能时，" +
            "需由您本人确认已完成必要的前置准备（如解锁 Bootloader、备份数据）。",
        "四、禁止行为" to
            "不得使用本应用从事侵害他人合法权益、绕过他人设备安全措施、传播恶意软件或其他违法违规活动。",
        "五、高权限风险" to
            "设备所有者、无障碍服务、Root 与内核模块均属系统级操作，存在导致设备异常、数据丢失" +
            "甚至无法开机的风险。启用前请务必自行备份数据，并确认了解相关风险。",
        "六、免责声明" to
            "本应用按现状提供，不对可用性、稳定性、适配性作任何明示或默示担保。因使用或无法使用本应用" +
            "造成的任何直接或间接损失，作者不承担责任，法律法规另有强制性规定的除外。",
        "七、第三方组件" to
            "本应用包含若干开源组件，其使用受各自许可协议约束，详见「开源许可」页面。",
        "八、协议更新" to
            "作者可能更新本协议，继续使用即表示接受更新后的条款；若不接受，应停止使用本应用。"
    )

    /** 隐私政策（分条） */
    val privacySections: List<Pair<String, String>> = listOf(
        "一、总体原则" to
            "本应用核心功能在本机运行，作者不运营用于收集您个人信息的服务器，" +
            "也不会将您的应用列表、使用记录或设备信息上传至作者控制的服务器。",
        "二、本地处理的数据" to
            "为实现应用锁、冻结、隔离与可疑弹窗拦截，本应用需读取已安装应用列表、应用启用状态、" +
            "前台窗口信息等数据。这些数据仅在本机内存或本机存储中使用，不会外发。",
        "三、无障碍服务" to
            "无障碍服务用于识别前台应用与可疑系统弹窗，仅在您手动开启后生效，可随时在系统设置中关闭；" +
            "本应用不会通过该服务读取您的输入内容、聊天记录或屏幕文字。",
        "四、高权限功能" to
            "设备所有者、Root 与内核模块仅用于执行您在本机发起的操作，相关命令与结果不会发送到外部。",
        "五、网络请求" to
            "本应用仅在检查更新、加载公告或您主动触发相关功能时发起网络请求，请求内容不包含可用于识别" +
            "个人身份的信息。",
        "六、权限最小化" to
            "本应用只在实现对应功能时申请必要权限。您拒绝某项权限时，仅该功能不可用，其它功能不受影响。",
        "七、数据删除" to
            "本应用的配置与记录保存在应用私有目录中，卸载应用或清除应用数据即可删除；" +
            "作者无法访问、也无法代您删除这些本地数据。",
        "八、未成年人保护" to
            "若您为未成年人，请在监护人指导下阅读本政策并使用本应用。",
        "九、政策更新" to
            "本政策如有更新将在应用内公示；若您不同意更新内容，请停止使用本应用。"
    )

    @Composable
    fun SectionHeader(text: String) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 22.dp, bottom = 8.dp)
        )
    }

    @Composable
    fun Paragraph(title: String, body: String) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 21.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    /** 协议入口行：图标 + 标题 + 副标题 + 箭头 */
    @Composable
    fun EntryRow(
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    icon,
                    null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text(
                        summary,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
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

    val userAgreementIcon: ImageVector get() = Icons.Outlined.Gavel
    val privacyIcon: ImageVector get() = Icons.Outlined.PrivacyTip
    val openSourceIcon: ImageVector get() = Icons.Outlined.Workspaces
}
