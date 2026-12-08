package app.capsa.feature.rankings.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.rankings.ProviderConfigTarget

@Composable
internal fun ProviderConfigDialog(
    target: ProviderConfigTarget,
    initialValue: String,
    canDisconnect: Boolean,
    onDismiss: () -> Unit,
    onDisconnect: () -> Unit,
    onSave: (String) -> Unit,
) {
    val colors = LocalCapsaColors.current
    var fieldValue by remember(target.id) { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurface,
        title = {
            Text("Configure ${target.name}", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = target.helper,
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = fieldValue,
                    onValueChange = { fieldValue = it },
                    label = { Text(target.fieldLabel) },
                    placeholder = { Text(target.placeholder) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.borderStrong,
                        focusedLabelColor = colors.accent,
                        unfocusedLabelColor = colors.muted,
                        focusedTextColor = colors.onSurface,
                        unfocusedTextColor = colors.onSurface,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (canDisconnect) {
                    TextButton(onClick = onDisconnect) {
                        Text("Disconnect", color = colors.blocked)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.muted)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(fieldValue) }) {
                Text("Save", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
