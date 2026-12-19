package mio.lock.kill.ui.md3.page.selector.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.selector.SortType

@Composable
fun AppSelectorSortRow(
    sortType: SortType,
    isDescending: Boolean,
    showSystemApps: Boolean,
    onSortChange: (SortType) -> Unit,
    onToggleOrder: () -> Unit,
    onToggleSystemApps: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SortType.entries.forEach { sort ->
            FilterChip(
                selected = sortType == sort,
                onClick = { onSortChange(sort) },
                label = { Text(sort.label, fontSize = 12.sp) }
            )
        }

        Spacer(Modifier.weight(1f))

        FilterChip(
            selected = showSystemApps,
            onClick = onToggleSystemApps,
            label = { Text("系统应用", fontSize = 12.sp) }
        )

        IconButton(onClick = onToggleOrder, modifier = Modifier.size(32.dp)) {
            Icon(
                if (isDescending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                null,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}