package app.capsa.feature.library.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import kotlin.math.roundToInt

private val ProgressPresetPercentages = listOf(0, 25, 50, 75, 100)

@Composable
internal fun EditProgressDialog(
    workTitle: String,
    initialProgressPercent: Float,
    chapterCount: Int,
    onSave: (progressFraction: Float, syncChapters: Boolean, markCompletedAtFull: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    var sliderPercent by remember(initialProgressPercent) {
        mutableFloatStateOf((initialProgressPercent.coerceIn(0f, 1f) * 100f).roundToInt().toFloat())
    }
    var syncChapters by remember { mutableStateOf(true) }
    val roundedPercent = sliderPercent.roundToInt().coerceIn(0, 100)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Reading Progress",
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
                    text = "$roundedPercent%",
                    color = if (roundedPercent == 100) colors.verified else colors.accent,
                    style = MaterialTheme.typography.displayLarge,
                )

                ProgressPresetChipRow(
                    selectedPercent = roundedPercent,
                    onSelect = { sliderPercent = it.toFloat() },
                )

                Slider(
                    value = sliderPercent,
                    onValueChange = { sliderPercent = it },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = if (roundedPercent == 100) colors.verified else colors.accent,
                        activeTrackColor = if (roundedPercent == 100) colors.verified else colors.accent,
                        inactiveTrackColor = colors.surfaceHighest,
                    ),
                )

                if (chapterCount > 0) {
                    val syncLabel = when (roundedPercent) {
                        100 -> "Mark status Completed & all $chapterCount chapters read"
                        0 -> "Reset all chapters to unread"
                        else -> "Sync chapter cards to match $roundedPercent%"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceLow)
                            .clickable { syncChapters = !syncChapters }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = syncChapters,
                            onCheckedChange = { syncChapters = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = colors.accent,
                                checkmarkColor = colors.onAccent,
                                uncheckedColor = colors.muted,
                            ),
                        )
                        Text(
                            text = syncLabel,
                            color = colors.onSurface,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        roundedPercent / 100f,
                        syncChapters,
                        roundedPercent == 100,
                    )
                },
            ) {
                Text("Save", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
private fun ProgressPresetChipRow(
    selectedPercent: Int,
    onSelect: (Int) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ProgressPresetPercentages.forEach { preset ->
            val isSelected = selectedPercent == preset
            val chipBg = when {
                isSelected && preset == 100 -> colors.verified
                isSelected -> colors.accent
                else -> colors.surfaceHigh
            }
            val chipFg = if (isSelected) colors.onAccent else colors.onSurface
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(chipBg)
                    .border(
                        width = 0.75.dp,
                        color = if (isSelected) chipBg else colors.border,
                        shape = RoundedCornerShape(10.dp),
                    )
                    .clickable { onSelect(preset) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$preset%",
                    color = chipFg,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun CompleteWorkPromptDialog(
    workTitle: String,
    currentPercent: Int,
    chapterCount: Int,
    onSetFullCompletion: () -> Unit,
    onKeepCurrentProgress: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = "Set progress to 100%?",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            val chapterNote = if (chapterCount > 0) {
                " and mark all $chapterCount chapters as completed"
            } else {
                ""
            }
            Text(
                text = "$workTitle is currently at $currentPercent%. Would you like to set its " +
                    "completion to 100%$chapterNote?",
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        dismissButton = {
            TextButton(onClick = onKeepCurrentProgress) {
                Text("Keep $currentPercent%", color = colors.muted)
            }
        },
        confirmButton = {
            TextButton(onClick = onSetFullCompletion) {
                Text("Set to 100%", color = colors.verified, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
