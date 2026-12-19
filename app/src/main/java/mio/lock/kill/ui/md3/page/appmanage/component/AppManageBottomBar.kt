package mio.lock.kill.ui.md3.page.appmanage.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class ManageAction(
    val label: String,
    val onClick: () -> Unit,
    /** 危险操作（删除类）用 error 色 */
    val danger: Boolean = false
)

/**
 * 批量操作栏。
 *
 * 九个操作平铺会很长，这里按语义分组：
 *  冻结|解冻 · 挂起|解挂 · 隐藏|解隐 · 删除|强删 · 恢复
 * 每组用一张小底板隔开，视觉上成簇而不是一条长串。
 */
@Composable
fun AppManageBottomBar(
    selectedCount: Int,
    busy: Boolean,
    actions: List<ManageAction>
) {
    val cs = MaterialTheme.colorScheme

    Surface(
        color = cs.surfaceContainer,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "已选 $selectedCount 个应用",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (busy) "处理中…" else "点击执行",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (busy) cs.primary else cs.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(actions) { a ->
                    val tone = if (a.danger) cs.error else cs.primary
                    AssistChip(
                        onClick = a.onClick,
                        enabled = !busy && selectedCount > 0,
                        label = {
                            Text(
                                a.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        shape = CircleShape,
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = tone.copy(alpha = 0.10f),
                            labelColor = tone
                        ),
                        border = null
                    )
                }
            }
        }
    }
}
