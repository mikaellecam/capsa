package app.capsa.feature.reader.book.sheets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.capsa.core.model.ReaderNightModeConfig
import app.capsa.feature.reader.book.components.NightModeAmberColor
import app.capsa.feature.reader.book.components.ReaderChromePalette
import app.capsa.feature.reader.book.components.formatMinutesOfDay
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NightModeWarmthSheet(
    config: ReaderNightModeConfig,
    isNightModeActive: Boolean,
    palette: ReaderChromePalette,
    onToggleNightMode: () -> Unit,
    onPreviewWarmth: (Float) -> Unit,
    onCommitWarmth: (Float) -> Unit,
    onCancelPreview: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    var isPreviewing by remember { mutableStateOf(false) }
    var latestPreviewWarmth by remember { mutableStateOf<Float?>(null) }
    var hadDrag by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { onCancelPreview() }
    }

    val finishPreview = {
        if (isPreviewing) {
            isPreviewing = false
            val committed = latestPreviewWarmth
            latestPreviewWarmth = null
            if (committed != null) {
                onCommitWarmth(committed)
            } else {
                onCancelPreview()
            }
        }
    }

    LaunchedEffect(isDragged) {
        if (isDragged) {
            hadDrag = true
            isPreviewing = true
            latestPreviewWarmth = config.warmth
            onPreviewWarmth(config.warmth)
        } else if (hadDrag) {
            hadDrag = false
            finishPreview()
        }
    }

    val sheetChromeAlpha by animateFloatAsState(
        targetValue = if (isPreviewing) 0f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "nightModeSheetChromeAlpha",
    )
    val previewPillAlpha by animateFloatAsState(
        targetValue = if (isPreviewing) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "nightModePreviewPillAlpha",
    )

    val displayedWarmth = (latestPreviewWarmth ?: config.warmth).coerceIn(
        ReaderNightModeConfig.MIN_WARMTH,
        ReaderNightModeConfig.MAX_WARMTH,
    )
    val warmthPercent = (displayedWarmth * 100f).roundToInt()
    val scheduleSubtitle = if (config.scheduleEnabled) {
        "Auto ${formatMinutesOfDay(config.startMinutes)} – ${formatMinutesOfDay(config.endMinutes)}"
    } else if (isNightModeActive) {
        "Blue-light eye protection active"
    } else {
        "Warm amber tint for comfortable night reading"
    }

    val baseScrim = BottomSheetDefaults.ScrimColor
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.hudSurface.copy(alpha = sheetChromeAlpha),
        contentColor = palette.onSurface,
        scrimColor = baseScrim.copy(alpha = baseScrim.alpha * sheetChromeAlpha),
        tonalElevation = 0.dp,
        dragHandle = {
            Box(modifier = Modifier.graphicsLayer { alpha = sheetChromeAlpha }) {
                BottomSheetDefaults.DragHandle()
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .graphicsLayer { alpha = sheetChromeAlpha },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(NightModeAmberColor.copy(alpha = if (isNightModeActive) 0.18f else 0.08f))
                        .border(
                            0.75.dp,
                            NightModeAmberColor.copy(alpha = if (isNightModeActive) 0.5f else 0.25f),
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DarkMode,
                        contentDescription = null,
                        tint = NightModeAmberColor,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Night Mode",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.onSurface,
                    )
                    Text(
                        text = scheduleSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted,
                    )
                }
                Switch(
                    checked = isNightModeActive,
                    onCheckedChange = { onToggleNightMode() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.onAccent,
                        checkedTrackColor = NightModeAmberColor,
                        uncheckedThumbColor = palette.muted,
                        uncheckedTrackColor = palette.surfaceElevated,
                        uncheckedBorderColor = palette.border,
                    ),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.hudSurface.copy(alpha = 0.90f * previewPillAlpha))
                    .border(1.dp, palette.border.copy(alpha = previewPillAlpha), RoundedCornerShape(14.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Warmth",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.onSurface,
                    )
                    Text(
                        text = "$warmthPercent%",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPreviewing || isNightModeActive) NightModeAmberColor else palette.muted,
                    )
                }
                Slider(
                    value = displayedWarmth,
                    onValueChange = { next ->
                        isPreviewing = true
                        latestPreviewWarmth = next
                        onPreviewWarmth(next)
                    },
                    onValueChangeFinished = finishPreview,
                    valueRange = ReaderNightModeConfig.MIN_WARMTH..ReaderNightModeConfig.MAX_WARMTH,
                    interactionSource = interactionSource,
                    colors = SliderDefaults.colors(
                        thumbColor = NightModeAmberColor,
                        activeTrackColor = NightModeAmberColor,
                        inactiveTrackColor = palette.border,
                    ),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = sheetChromeAlpha }
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surfaceElevated)
                    .border(0.75.dp, palette.border, RoundedCornerShape(12.dp))
                    .clickable {
                        onDismiss()
                        onOpenSettings()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = NightModeAmberColor,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Auto schedule & settings",
                    color = palette.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = palette.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
