package mio.lock.kill.ui.md3.page.protect.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

@Composable
fun PackageInputRow(
    packageName: String,
    onPackageChange: (String) -> Unit,
    onOpenApp: () -> Unit,
    onSelectApp: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = packageName,
            onValueChange = onPackageChange,
            modifier = Modifier.weight(1f),
            placeholder = {
                Text(
                    "输入应用包名",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onOpenApp() })
        )

        FilledTonalIconButton(
            onClick = onOpenApp,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(Icons.Filled.OpenInNew, "打开应用", modifier = Modifier.size(20.dp))
        }

        FilledTonalIconButton(
            onClick = onSelectApp,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(Icons.Filled.Apps, "选择应用", modifier = Modifier.size(20.dp))
        }
    }
}