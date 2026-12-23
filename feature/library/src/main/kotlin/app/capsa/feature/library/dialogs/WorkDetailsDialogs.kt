package app.capsa.feature.library.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.ReadingStatus
import app.capsa.feature.library.displayLabel
import app.capsa.feature.library.formatRatingCompact
import kotlin.math.roundToInt

private val SelectableReadingStatuses = listOf(
    ReadingStatus.READING,
    ReadingStatus.PLAN_TO_READ,
    ReadingStatus.COMPLETED,
    ReadingStatus.ON_HOLD,
    ReadingStatus.DROPPED,
    ReadingStatus.UNTRACKED,
)

@Composable
internal fun ReadingStatusPickerDialog(
    currentStatus: ReadingStatus,
    onSelect: (ReadingStatus) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = "Reading Status",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SelectableReadingStatuses.forEach { status ->
                    StatusOptionRow(
                        status = status,
                        selected = status == currentStatus,
                        onSelect = { onSelect(status) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = colors.accent)
            }
        },
    )
}

@Composable
internal fun ConfirmDeleteWorkDialog(
    workTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = "Delete from library?",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Text(
                text = "\"$workTitle\", its progress and highlights, and Capsa's copy of the file will be deleted. " +
                    "This can't be undone. Files elsewhere on your device aren't touched.",
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Delete", color = colors.blocked, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
private fun StatusOptionRow(
    status: ReadingStatus,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.surfaceHighest else colors.surfaceLow)
            .border(
                width = 1.dp,
                color = if (selected) colors.accent else colors.border,
                shape = shape,
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = status.displayLabel(),
            color = if (selected) colors.onSurface else colors.muted,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun PersonalRatingDialog(
    workTitle: String,
    initialRating: Float?,
    onSave: (Float?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    var sliderValue by remember(initialRating) {
        mutableFloatStateOf((initialRating ?: 8.0f).coerceIn(0f, 10f))
    }
    val snappedValue = (sliderValue * 2f).roundToInt() / 2f

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Personal Rating",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = workTitle,
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "${formatRatingCompact(snappedValue)} / 10",
                    color = colors.accent,
                    style = MaterialTheme.typography.displayLarge,
                )

                RatingStarRow(
                    snappedValue = snappedValue,
                    onSelectRating = { sliderValue = it },
                )

                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    valueRange = 0f..10f,
                    steps = 19,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent,
                        inactiveTrackColor = colors.surfaceHighest,
                    ),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("0", color = colors.muted, style = MaterialTheme.typography.labelSmall)
                    Text("5", color = colors.muted, style = MaterialTheme.typography.labelSmall)
                    Text("10", color = colors.muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (initialRating != null) {
                    TextButton(onClick = { onSave(null) }) {
                        Text("Clear", color = colors.blocked)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.muted)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(snappedValue) }) {
                Text("Save", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
private fun RatingStarRow(
    snappedValue: Float,
    onSelectRating: (Float) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (starIndex in 1..5) {
            val threshold = starIndex * 2f
            val filled = snappedValue >= threshold - 0.5f
            Icon(
                imageVector = if (filled) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                contentDescription = "Set rating to ${threshold.toInt()}",
                tint = if (filled) colors.accent else colors.muted,
                modifier = Modifier
                    .size(30.dp)
                    .clickable { onSelectRating(threshold) },
            )
        }
    }
}
