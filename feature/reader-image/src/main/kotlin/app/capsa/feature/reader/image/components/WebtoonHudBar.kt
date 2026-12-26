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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.Chapter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun WebtoonTopHud(
    title: String,
    subtitle: String,
    progressPct: Int,
    autoScrollPlaying: Boolean,
    sheetExpanded: Boolean,
    onBack: () -> Unit,
    onFollow: (() -> Unit)?,
    onToggleAutoScroll: () -> Unit,
    onToggleSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    ReaderTopHudBar(
        title = title,
        subtitle = subtitle,
        badgeText = "$progressPct%",
        onBack = onBack,
        modifier = modifier,
    ) {
        onFollow?.let { FollowSeriesButton(onClick = it) }
        IconButton(onClick = onToggleAutoScroll, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = if (autoScrollPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (autoScrollPlaying) "Pause auto-scroll" else "Start auto-scroll",
                tint = if (autoScrollPlaying) colors.accent else colors.onSurface,
            )
        }
        IconButton(onClick = onToggleSheet, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = "Webtoon reader settings",
                tint = if (sheetExpanded) colors.accent else colors.onSurface,
            )
        }
    }
}

@Composable
internal fun WebtoonBottomHudSheet(
    currentStripIndex: Int,
    stripCount: Int,
    progressPct: Int,
    sidePaddingDp: Int,
    autoScrollPlaying: Boolean,
    autoScrollSpeed: Float,
    brightnessDim: Float,
    sheetExpanded: Boolean,
    chapters: List<Chapter>,
    activeChapterIndex: Int,
    onScrubStrip: (Int) -> Unit,
    onToggleAutoScroll: () -> Unit,
    onAutoScrollSpeedChange: (Float) -> Unit,
    onSidePaddingChange: (Int) -> Unit,
    onBrightnessDimChange: (Float) -> Unit,
    onToggleSheet: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    modifier: Modifier = Modifier,
    partControls: @Composable () -> Unit = {},
) {
    val colors = LocalCapsaColors.current
    val sheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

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

        WebtoonScrubberRow(
            currentStripIndex = currentStripIndex,
            stripCount = stripCount,
            progressPct = progressPct,
            onScrubStrip = onScrubStrip,
        )

        WebtoonQuickActionRow(
            sidePaddingDp = sidePaddingDp,
            autoScrollPlaying = autoScrollPlaying,
            autoScrollSpeed = autoScrollSpeed,
            onToggleAutoScroll = onToggleAutoScroll,
            onSidePaddingChange = onSidePaddingChange,
        )

        AnimatedVisibility(
            visible = sheetExpanded,
            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
        ) {
            WebtoonExpandedSettings(
                sidePaddingDp = sidePaddingDp,
                autoScrollSpeed = autoScrollSpeed,
                brightnessDim = brightnessDim,
                chapters = chapters,
                activeChapterIndex = activeChapterIndex,
                onSidePaddingChange = onSidePaddingChange,
                onAutoScrollSpeedChange = onAutoScrollSpeedChange,
                onBrightnessDimChange = onBrightnessDimChange,
                onSelectChapter = onSelectChapter,
                partControls = partControls,
            )
        }
    }
}

@Composable
private fun WebtoonScrubberRow(
    currentStripIndex: Int,
    stripCount: Int,
    progressPct: Int,
    onScrubStrip: (Int) -> Unit,
) {
    val colors = LocalCapsaColors.current
    val maxIdx = (stripCount - 1).coerceAtLeast(1)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "${currentStripIndex + 1} / $stripCount",
            color = colors.muted,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
        )

        Slider(
            value = currentStripIndex.coerceIn(0, maxIdx).toFloat(),
            onValueChange = { raw -> onScrubStrip(raw.roundToInt()) },
            valueRange = 0f..maxIdx.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.surfaceHighest,
            ),
            modifier = Modifier.weight(1f),
        )

        Text(
            text = "$progressPct%",
            color = colors.onSurface,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun WebtoonQuickActionRow(
    sidePaddingDp: Int,
    autoScrollPlaying: Boolean,
    autoScrollSpeed: Float,
    onToggleAutoScroll: () -> Unit,
    onSidePaddingChange: (Int) -> Unit,
) {
    val colors = LocalCapsaColors.current
    val pillShape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1.2f)
                .heightIn(min = 42.dp)
                .clip(pillShape)
                .background(if (autoScrollPlaying) colors.accent else colors.surfaceHigh)
                .border(1.dp, if (autoScrollPlaying) colors.accent else colors.border, pillShape)
                .clickable(onClick = onToggleAutoScroll)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (autoScrollPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = if (autoScrollPlaying) colors.onAccent else colors.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (autoScrollPlaying) {
                    "Auto · ${String.format(Locale.ROOT, "%.1fx", autoScrollSpeed)}"
                } else {
                    "Auto-Scroll"
                },
                color = if (autoScrollPlaying) colors.onAccent else colors.onSurface,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 42.dp)
                .clip(pillShape)
                .background(if (sidePaddingDp > 0) colors.accent else colors.surfaceHigh)
                .border(1.dp, if (sidePaddingDp > 0) colors.accent else colors.border, pillShape)
                .clickable { onSidePaddingChange(nextSidePaddingPreset(sidePaddingDp)) }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.FormatIndentIncrease,
                contentDescription = null,
                tint = if (sidePaddingDp > 0) colors.onAccent else colors.muted,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (sidePaddingDp == 0) "Full Bleed" else "${sidePaddingDp}dp Pad",
                color = if (sidePaddingDp > 0) colors.onAccent else colors.onSurface,
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WebtoonExpandedSettings(
    sidePaddingDp: Int,
    autoScrollSpeed: Float,
    brightnessDim: Float,
    chapters: List<Chapter>,
    activeChapterIndex: Int,
    onSidePaddingChange: (Int) -> Unit,
    onAutoScrollSpeedChange: (Float) -> Unit,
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

        ReaderSliderSetting(
            icon = Icons.AutoMirrored.Rounded.FormatIndentIncrease,
            label = "Horizontal Side Padding",
            valueLabel = "${sidePaddingDp}dp",
            value = sidePaddingDp.toFloat(),
            valueRange = 0f..32f,
            steps = 7,
            onValueChange = { onSidePaddingChange(it.roundToInt()) },
        )

        ReaderSliderSetting(
            icon = Icons.Rounded.PlayArrow,
            label = "Auto-Scroll Speed",
            valueLabel = String.format(Locale.ROOT, "%.1fx", autoScrollSpeed),
            value = autoScrollSpeed,
            valueRange = 0.5f..4.0f,
            onValueChange = onAutoScrollSpeedChange,
        )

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
                headerText = "EPISODES",
                chapters = chapters,
                activeChapterIndex = activeChapterIndex,
                onSelectChapter = onSelectChapter,
            )
        }

        partControls()
    }
}

private fun nextSidePaddingPreset(currentDp: Int): Int {
    return when {
        currentDp == 0 -> 12
        currentDp < 24 -> 24
        currentDp < 32 -> 32
        else -> 0
    }
}
