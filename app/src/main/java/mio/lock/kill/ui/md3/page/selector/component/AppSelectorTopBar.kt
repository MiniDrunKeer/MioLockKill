package mio.lock.kill.ui.md3.page.selector.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mio.lock.kill.ui.common.viewmodel.selector.SortType

@Composable
fun AppSelectorTopBar(
    isMultiSelect: Boolean,
    searchQuery: String,
    sortType: SortType,
    isDescending: Boolean,
    showSystemApps: Boolean,
    allVisibleSelected: Boolean,
    onCancel: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSortChange: (SortType) -> Unit,
    onToggleOrder: () -> Unit,
    onToggleSystemApps: () -> Unit,
    onToggleSelectAll: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.Filled.ArrowBack, "返回", tint = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                if (isMultiSelect) "选择多个应用" else "选择应用",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.weight(1f))
            if (isMultiSelect) {
                TextButton(onClick = onToggleSelectAll) {
                    Text(
                        if (allVisibleSelected) "取消全选" else "全选",
                        fontSize = 14.sp
                    )
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = { Text("搜索应用...", fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Filled.Search, null, modifier = Modifier.size(20.dp)) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Filled.Clear, "清除", modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )

        AppSelectorSortRow(
            sortType = sortType,
            isDescending = isDescending,
            showSystemApps = showSystemApps,
            onSortChange = onSortChange,
            onToggleOrder = onToggleOrder,
            onToggleSystemApps = onToggleSystemApps
        )
    }
}