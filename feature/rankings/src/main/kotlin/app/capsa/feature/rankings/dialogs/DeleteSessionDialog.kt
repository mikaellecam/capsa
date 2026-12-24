package app.capsa.feature.rankings.dialogs

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.rankings.SessionRowItem

@Composable
internal fun DeleteSessionDialog(
    item: SessionRowItem,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.muted,
        title = { Text("Delete this session?", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                "${item.workTitle}, ${item.durationLabel}. It will no longer count in your stats or streak. " +
                    "Your place in the book stays the same.",
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Delete", color = colors.blocked) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = colors.muted) }
        },
    )
}
