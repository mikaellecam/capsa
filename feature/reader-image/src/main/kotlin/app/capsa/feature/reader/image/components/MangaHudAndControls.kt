package app.capsa.feature.reader.image.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.Chapter
import app.capsa.core.model.ImageReaderPreferences
import app.capsa.core.model.MangaDirection
import app.capsa.core.model.MangaLayoutMode
import kotlin.math.roundToInt

@Composable
internal fun MangaTopHud(
    title: String,
    subtitle: String,
    pageCounterText: String,
    sheetExpanded: Boolean,
    onBack: () -> Unit,
    onFollow: (() -> Unit)?,
    onToggleSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    ReaderTopHudBar(
        title = title,
        subtitle = subtitle,
        badgeText = pageCounterText,
        onBack = onBack,
        modifier = modifier,
    ) {
        onFollow?.let { FollowSeriesButton(onClick = it) }
        IconButton(onClick = onToggleSheet, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = "Reader display settings",
                tint = if (sheetExpanded) colors.accent else colors.onSurface,
            )
        }
    }
}

@Composable
internal fun MangaBottomHudSheet(
    currentSpreadIndex: Int,
    spreadCount: Int,
    pageCounterText: String,
    prefs: ImageReaderPreferences,
    brightnessDim: Float,
    sheetExpanded: Boolean,
    chapters: List<Chapter>,
    activeChapterIndex: Int,
    onScrubSpread: (Int) -> Unit,
    onToggleSheet: () -> Unit,
    onSelectDirection: (MangaDirection) -> Unit,
    onSelectLayoutMode: (MangaLayoutMode) -> Unit,
    onToggleAutoCrop: (Boolean) -> Unit,
    onBrightnessDimChange: (Float) -> Unit,
    onSelectChapter: (Int) -> Unit,
    modifier: Modifier = Modifier,
    partControls: @Composable () -> Unit = {},
) {
    val colors = LocalCapsaColors.current
    val sheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    val isRtl = prefs.direction == MangaDirection.RTL

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(sheetShape)
            .background(colors.surface.copy(alpha = 0.95f))
            .border(0.75.dp, colors.borderStrong.copy(alpha = 0.7f), sheetShape)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ReaderSheetHandle(
            onClick = onToggleSheet,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )

        MangaScrubberRow(
            currentSpreadIndex = currentSpreadIndex,
            spreadCount = spreadCount,
            isRtl = isRtl,
            onScrubSpread = onScrubSpread,
        )

        MangaQuickToggleRow(
            prefs = prefs,
            onSelectDirection = onSelectDirection,
            onSelectLayoutMode = onSelectLayoutMode,
            onToggleAutoCrop = onToggleAutoCrop,
        )

        AnimatedVisibility(
            visible = sheetExpanded,
            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
        ) {
            MangaExpandedSheetBody(
                prefs = prefs,
                brightnessDim = brightnessDim,
                chapters = chapters,
                activeChapterIndex = activeChapterIndex,
                pageCounterText = pageCounterText,
                onSelectDirection = onSelectDirection,
                onSelectLayoutMode = onSelectLayoutMode,
                onToggleAutoCrop = onToggleAutoCrop,
                onBrightnessDimChange = onBrightnessDimChange,
                onSelectChapter = onSelectChapter,
                partControls = partControls,
            )
        }
    }
}

@Composable
private fun MangaScrubberRow(
    currentSpreadIndex: Int,
    spreadCount: Int,
    isRtl: Boolean,
    onScrubSpread: (Int) -> Unit,
) {
    val colors = LocalCapsaColors.current
    val maxIdx = (spreadCount - 1).coerceAtLeast(1)
    val sliderValue = if (isRtl) {
        (maxIdx - currentSpreadIndex).coerceIn(0, maxIdx).toFloat()
    } else {
        currentSpreadIndex.coerceIn(0, maxIdx).toFloat()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(
            onClick = { onScrubSpread(currentSpreadIndex + if (isRtl) 1 else -1) },
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = if (isRtl) "Next page" else "Previous page",
                tint = colors.onSurface,
            )
        }

        Slider(
            value = sliderValue,
            onValueChange = { raw ->
                val rounded = raw.roundToInt().coerceIn(0, maxIdx)
                onScrubSpread(if (isRtl) maxIdx - rounded else rounded)
            },
            valueRange = 0f..maxIdx.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.surfaceHighest,
            ),
            modifier = Modifier.weight(1f),
        )

        IconButton(
            onClick = { onScrubSpread(currentSpreadIndex + if (isRtl) -1 else 1) },
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = if (isRtl) "Previous page" else "Next page",
                tint = colors.onSurface,
            )
        }
    }
}

@Composable
private fun MangaQuickToggleRow(
    prefs: ImageReaderPreferences,
    onSelectDirection: (MangaDirection) -> Unit,
    onSelectLayoutMode: (MangaLayoutMode) -> Unit,
    onToggleAutoCrop: (Boolean) -> Unit,
) {
    val isRtl = prefs.direction == MangaDirection.RTL
    val isSpread = prefs.layoutMode == MangaLayoutMode.DOUBLE_SPREAD

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReaderQuickChip(
            label = if (isRtl) "RTL Manga" else "LTR Comics",
            icon = Icons.Rounded.SwapHoriz,
            selected = isRtl,
            onClick = { onSelectDirection(if (isRtl) MangaDirection.LTR else MangaDirection.RTL) },
            modifier = Modifier.weight(1f),
        )
        ReaderQuickChip(
            label = if (isSpread) "Spread" else "Single",
            icon = Icons.Rounded.AutoStories,
            selected = isSpread,
            onClick = {
                val next = if (isSpread) MangaLayoutMode.SINGLE else MangaLayoutMode.DOUBLE_SPREAD
                onSelectLayoutMode(next)
            },
            modifier = Modifier.weight(1f),
        )
        ReaderQuickChip(
            label = "Auto-Crop",
            icon = Icons.Rounded.Crop,
            selected = prefs.autoCropMargins,
            onClick = { onToggleAutoCrop(!prefs.autoCropMargins) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MangaExpandedSheetBody(
    prefs: ImageReaderPreferences,
    brightnessDim: Float,
    chapters: List<Chapter>,
    activeChapterIndex: Int,
    pageCounterText: String,
    onSelectDirection: (MangaDirection) -> Unit,
    onSelectLayoutMode: (MangaLayoutMode) -> Unit,
    onToggleAutoCrop: (Boolean) -> Unit,
    onBrightnessDimChange: (Float) -> Unit,
    onSelectChapter: (Int) -> Unit,
    partControls: @Composable () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val brightnessPct = ((1f - brightnessDim) * 100f).roundToInt().coerceIn(25, 100)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HorizontalDivider(thickness = 0.75.dp, color = colors.border)

        ReaderSegmentedControl(
            title = "Reading Direction",
            leftLabel = "RTL Manga",
            rightLabel = "LTR Comics",
            leftSelected = prefs.direction == MangaDirection.RTL,
            onSelectLeft = { onSelectDirection(MangaDirection.RTL) },
            onSelectRight = { onSelectDirection(MangaDirection.LTR) },
        )

        ReaderSegmentedControl(
            title = "Page Layout",
            leftLabel = "Single Page",
            rightLabel = "Double Spread",
            leftSelected = prefs.layoutMode == MangaLayoutMode.SINGLE,
            onSelectLeft = { onSelectLayoutMode(MangaLayoutMode.SINGLE) },
            onSelectRight = { onSelectLayoutMode(MangaLayoutMode.DOUBLE_SPREAD) },
        )

        AutoCropSwitchCard(enabled = prefs.autoCropMargins, onToggle = onToggleAutoCrop)

        ReaderSliderSetting(
            icon = Icons.Rounded.Brightness6,
            label = "Screen Brightness",
            valueLabel = "$brightnessPct%",
            value = 1f - brightnessDim,
            valueRange = 0.25f..1f,
            onValueChange = { bright -> onBrightnessDimChange(1f - bright) },
        )

        if (chapters.size > 1) {
            ReaderChapterPillRow(
                headerText = "CHAPTERS · $pageCounterText",
                chapters = chapters,
                activeChapterIndex = activeChapterIndex,
                onSelectChapter = onSelectChapter,
            )
        }

        partControls()
    }
}

@Composable
private fun AutoCropSwitchCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceHigh)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .clickable { onToggle(!enabled) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = Icons.Rounded.Crop,
                contentDescription = null,
                tint = if (enabled) colors.accent else colors.muted,
                modifier = Modifier.size(20.dp),
            )
            Column {
                Text(
                    text = "Auto-Crop Margins",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Trims white & black page scan borders",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Switch(
            checked = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.muted,
                uncheckedTrackColor = colors.surfaceHighest,
            ),
        )
    }
}
