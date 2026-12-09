package app.capsa.feature.reader.book.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.LocalNightModeController
import app.capsa.core.model.ReaderNightModeConfig
import kotlin.math.roundToInt

private enum class NightModeTimeTarget {
    START,
    END,
}

@Composable
internal fun NightModeSettingsCard(
    config: ReaderNightModeConfig,
    highlightPulse: Float = 0f,
    onToggleEnabled: (Boolean) -> Unit,
    onWarmthChange: (Float) -> Unit,
    onToggleSchedule: (Boolean) -> Unit,
    onScheduleTimesChange: (startMinutes: Int, endMinutes: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val nightController = LocalNightModeController.current
    var editingTimeTarget by remember { mutableStateOf<NightModeTimeTarget?>(null) }
    var draftWarmth by remember(config.warmth) { mutableFloatStateOf(config.warmth) }
    val pulse = highlightPulse.coerceIn(0f, 1f)
    val cardBorderColor = lerp(colors.border, NightModeAmberColor, pulse)
    val cardBorderWidth = (1f + 1.25f * pulse).dp
    val cardBackgroundColor = lerp(colors.surface, NightModeAmberColor.copy(alpha = 0.16f), pulse)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBackgroundColor)
            .border(cardBorderWidth, cardBorderColor, RoundedCornerShape(16.dp)),
    ) {
        val statusSubtitle = when {
            config.scheduleEnabled -> {
                "Auto ${formatMinutesOfDay(config.startMinutes)} – ${formatMinutesOfDay(config.endMinutes)}"
            }
            config.enabled -> "Warm amber filter active in the reader"
            else -> "Reduces harsh blue light while keeping true blacks"
        }
        NightModeToggleRow(
            icon = Icons.Rounded.DarkMode,
            iconTint = NightModeAmberColor,
            title = "Night Mode",
            subtitle = statusSubtitle,
            checked = config.enabled,
            onCheckedChange = onToggleEnabled,
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 60.dp),
            color = colors.border,
            thickness = 1.dp,
        )

        NightModeWarmthRow(
            warmth = draftWarmth,
            onValueChange = { next ->
                draftWarmth = next
                nightController?.previewWarmth(next)
            },
            onValueChangeFinished = {
                nightController?.cancelPreview()
                onWarmthChange(draftWarmth)
            },
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 60.dp),
            color = colors.border,
            thickness = 1.dp,
        )

        NightModeToggleRow(
            icon = Icons.Rounded.Schedule,
            iconTint = colors.accent,
            title = "Auto schedule",
            subtitle = "Turn Night Mode on and off automatically by time of day",
            checked = config.scheduleEnabled,
            onCheckedChange = onToggleSchedule,
        )

        AnimatedVisibility(visible = config.scheduleEnabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp, top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ScheduleTimePill(
                    label = "STARTS",
                    timeText = formatMinutesOfDay(config.startMinutes),
                    onClick = { editingTimeTarget = NightModeTimeTarget.START },
                    modifier = Modifier.weight(1f),
                )
                ScheduleTimePill(
                    label = "ENDS",
                    timeText = formatMinutesOfDay(config.endMinutes),
                    onClick = { editingTimeTarget = NightModeTimeTarget.END },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    editingTimeTarget?.let { target ->
        val initialMinutes = if (target == NightModeTimeTarget.START) {
            config.startMinutes
        } else {
            config.endMinutes
        }
        NightModeTimePickerDialog(
            title = if (target == NightModeTimeTarget.START) "Start Night Mode" else "End Night Mode",
            initialMinutes = initialMinutes,
            onConfirm = { pickedMinutes ->
                if (target == NightModeTimeTarget.START) {
                    onScheduleTimesChange(pickedMinutes, config.endMinutes)
                } else {
                    onScheduleTimesChange(config.startMinutes, pickedMinutes)
                }
                editingTimeTarget = null
            },
            onDismiss = { editingTimeTarget = null },
        )
    }
}

@Composable
private fun NightModeToggleRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.border, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = NightModeAmberColor,
                uncheckedThumbColor = colors.muted,
                uncheckedTrackColor = colors.surfaceHigh,
                uncheckedBorderColor = colors.borderStrong,
            ),
        )
    }
}

@Composable
private fun NightModeWarmthRow(
    warmth: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val clamped = warmth.coerceIn(ReaderNightModeConfig.MIN_WARMTH, ReaderNightModeConfig.MAX_WARMTH)
    val percent = (clamped * 100f).roundToInt()
    val swatchColor = applyWarmthToColor(Color(0xFFFAF9F5), clamped)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.surfaceHigh)
                    .border(0.75.dp, colors.border, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WbTwilight,
                    contentDescription = null,
                    tint = NightModeAmberColor,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Filter warmth",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Long-press Night in the reader for live page preview",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(0.75.dp, colors.borderStrong, CircleShape),
                )
                Text(
                    text = "$percent%",
                    color = NightModeAmberColor,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Slider(
            value = clamped,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = ReaderNightModeConfig.MIN_WARMTH..ReaderNightModeConfig.MAX_WARMTH,
            colors = SliderDefaults.colors(
                thumbColor = NightModeAmberColor,
                activeTrackColor = NightModeAmberColor,
                inactiveTrackColor = colors.border,
            ),
        )
    }
}

@Composable
private fun ScheduleTimePill(
    label: String,
    timeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceHigh)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            color = colors.muted,
            style = MaterialTheme.typography.labelSmall,
        )
        Text(
            text = timeText,
            color = colors.onSurface,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NightModeTimePickerDialog(
    title: String,
    initialMinutes: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val initialHour = (initialMinutes / 60).coerceIn(0, 23)
    val initialMinute = (initialMinutes % 60).coerceIn(0, 59)
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TimePicker(
                    state = pickerState,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = colors.surfaceHigh,
                        selectorColor = NightModeAmberColor,
                        containerColor = colors.surface,
                        timeSelectorSelectedContainerColor = NightModeAmberColor.copy(alpha = 0.22f),
                        timeSelectorUnselectedContainerColor = colors.surfaceHigh,
                        timeSelectorSelectedContentColor = colors.onSurface,
                        timeSelectorUnselectedContentColor = colors.muted,
                        clockDialSelectedContentColor = colors.onAccent,
                        clockDialUnselectedContentColor = colors.onSurface,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickerState.hour * 60 + pickerState.minute) }) {
                Text("Save", color = NightModeAmberColor, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
