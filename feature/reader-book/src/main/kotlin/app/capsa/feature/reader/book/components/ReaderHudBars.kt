package app.capsa.feature.reader.book.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.model.BookChapterEntry
import app.capsa.core.model.BookProgressBarMode
import app.capsa.feature.reader.book.computeBookCurrentPageIndex
import app.capsa.feature.reader.book.computeBookTotalPages
import app.capsa.feature.reader.book.resolveBookPageLocation
import kotlin.math.roundToInt

@Composable
internal fun ReaderBottomHud(
    unitLabel: String,
    isPdf: Boolean,
    progressBarMode: BookProgressBarMode,
    currentChapterIndex: Int,
    totalChapters: Int,
    currentVirtualPage: Int,
    totalVirtualPages: Int,
    chapterPageCounts: Map<Int, Int>,
    tocEntries: List<BookChapterEntry>,
    overallProgressFraction: Float,
    palette: ReaderChromePalette,
    isNightModeActive: Boolean,
    onSeekChapterPage: (Int) -> Unit,
    onSeekBookPosition: (chapterIndex: Int, pageFraction: Float) -> Unit,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    onToggleNightMode: () -> Unit,
    onOpenNightModeWarmth: () -> Unit,
    onOpenAppearance: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val useBookScrubber = !isPdf && progressBarMode == BookProgressBarMode.BOOK
    val bookTotalPages = remember(totalChapters, currentChapterIndex, totalVirtualPages, chapterPageCounts) {
        computeBookTotalPages(totalChapters, currentChapterIndex, totalVirtualPages, chapterPageCounts)
    }
    val bookCurrentPage = remember(currentChapterIndex, currentVirtualPage, totalVirtualPages, chapterPageCounts) {
        computeBookCurrentPageIndex(currentChapterIndex, currentVirtualPage, totalVirtualPages, chapterPageCounts)
    }
    val sliderTotal = when {
        isPdf -> totalChapters
        useBookScrubber -> bookTotalPages
        else -> totalVirtualPages
    }
    val committedSliderIndex = when {
        isPdf -> currentChapterIndex
        useBookScrubber -> bookCurrentPage
        else -> currentVirtualPage
    }.coerceIn(0, (sliderTotal - 1).coerceAtLeast(0))

    var scrubbingValue by remember(progressBarMode, isPdf) { mutableStateOf<Float?>(null) }
    val activeSliderValue = scrubbingValue ?: committedSliderIndex.toFloat()

    val progressCtx = remember(
        unitLabel,
        isPdf,
        useBookScrubber,
        currentChapterIndex,
        totalChapters,
        currentVirtualPage,
        totalVirtualPages,
        bookCurrentPage,
        bookTotalPages,
        overallProgressFraction,
        chapterPageCounts,
        tocEntries,
    ) {
        HudProgressContext(
            unitLabel = unitLabel,
            isPdf = isPdf,
            useBookScrubber = useBookScrubber,
            currentChapterIndex = currentChapterIndex,
            totalChapters = totalChapters,
            currentVirtualPage = currentVirtualPage,
            totalVirtualPages = totalVirtualPages,
            bookCurrentPage = bookCurrentPage,
            bookTotalPages = bookTotalPages,
            overallProgressFraction = overallProgressFraction,
            chapterPageCounts = chapterPageCounts,
            tocEntries = tocEntries,
        )
    }

    val displayState = remember(progressCtx, scrubbingValue) {
        resolveHudDisplayState(progressCtx, scrubbingValue?.roundToInt())
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.overviewBg)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (scrubbingValue != null) {
                Text(
                    text = displayState.chapterTitle,
                    color = palette.onSurface,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Crossfade(
                    targetState = displayState.chapterTitle,
                    animationSpec = tween(durationMillis = 240),
                    label = "hud_chapter_title_fade",
                ) { title ->
                    Text(
                        text = title,
                        color = palette.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Text(
                text = displayState.progressReadout,
                color = palette.muted,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (sliderTotal > 1) {
                Slider(
                    value = activeSliderValue.coerceIn(0f, (sliderTotal - 1).toFloat()),
                    onValueChange = { scrubbingValue = it },
                    onValueChangeFinished = {
                        val target = (scrubbingValue ?: activeSliderValue).roundToInt()
                        scrubbingValue = null
                        when {
                            isPdf -> onSeekChapterPage(target)
                            useBookScrubber -> {
                                val loc = resolveBookPageLocation(
                                    targetBookPage = target,
                                    totalUnits = totalChapters,
                                    currentIndex = currentChapterIndex,
                                    currentChapterPages = totalVirtualPages,
                                    chapterPageCounts = chapterPageCounts,
                                )
                                if (loc.chapterIndex == currentChapterIndex) {
                                    onSeekChapterPage(loc.pageInChapter)
                                } else {
                                    onSeekBookPosition(loc.chapterIndex, loc.chapterFraction)
                                }
                            }
                            else -> onSeekChapterPage(target)
                        }
                    },
                    valueRange = 0f..(sliderTotal - 1).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accent,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.border,
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = Color.Transparent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FontSizeSegmentedControl(
                palette = palette,
                onDecreaseFont = onDecreaseFont,
                onIncreaseFont = onIncreaseFont,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                HudIconLabelButton(
                    label = "Night",
                    contentDescription = "Toggle night mode. Long press to adjust warmth.",
                    icon = if (isNightModeActive) Icons.Rounded.DarkMode else Icons.Outlined.DarkMode,
                    active = isNightModeActive,
                    palette = palette,
                    onClick = onToggleNightMode,
                    onLongClick = onOpenNightModeWarmth,
                )
                HudIconLabelButton(
                    label = "Appearance",
                    contentDescription = "Appearance, typeface, theme and spacing",
                    icon = Icons.Rounded.Tune,
                    palette = palette,
                    onClick = onOpenAppearance,
                )
            }
        }
    }
}

private data class HudProgressContext(
    val unitLabel: String,
    val isPdf: Boolean,
    val useBookScrubber: Boolean,
    val currentChapterIndex: Int,
    val totalChapters: Int,
    val currentVirtualPage: Int,
    val totalVirtualPages: Int,
    val bookCurrentPage: Int,
    val bookTotalPages: Int,
    val overallProgressFraction: Float,
    val chapterPageCounts: Map<Int, Int>,
    val tocEntries: List<BookChapterEntry>,
)

private data class HudDisplayState(
    val chapterTitle: String,
    val progressReadout: String,
)

private fun resolveHudDisplayState(
    ctx: HudProgressContext,
    scrubbingTarget: Int?,
): HudDisplayState {
    if (ctx.isPdf) {
        val page = (scrubbingTarget ?: ctx.currentChapterIndex).coerceIn(0, (ctx.totalChapters - 1).coerceAtLeast(0))
        val pct = if (ctx.totalChapters <= 1) 100 else (((page + 1).toFloat() / ctx.totalChapters) * 100f).roundToInt()
        return HudDisplayState(
            chapterTitle = ctx.unitLabel,
            progressReadout = "Page ${page + 1} of ${ctx.totalChapters} · ${pct.coerceIn(0, 100)}%",
        )
    }
    if (ctx.useBookScrubber) {
        val targetBookPage = (scrubbingTarget ?: ctx.bookCurrentPage)
            .coerceIn(0, (ctx.bookTotalPages - 1).coerceAtLeast(0))
        val loc = resolveBookPageLocation(
            targetBookPage = targetBookPage,
            totalUnits = ctx.totalChapters,
            currentIndex = ctx.currentChapterIndex,
            currentChapterPages = ctx.totalVirtualPages,
            chapterPageCounts = ctx.chapterPageCounts,
        )
        val title = if (loc.chapterIndex == ctx.currentChapterIndex) {
            ctx.unitLabel
        } else {
            ctx.tocEntries.getOrNull(loc.chapterIndex)?.title?.takeIf { it.isNotBlank() }
                ?: "Chapter ${loc.chapterIndex + 1}"
        }
        val pct = if (ctx.bookTotalPages <= 1) {
            100
        } else {
            (((loc.bookPageIndex + 1).toFloat() / ctx.bookTotalPages.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        }
        return HudDisplayState(
            chapterTitle = title,
            progressReadout = "Page ${loc.bookPageIndex + 1} of ${ctx.bookTotalPages} · " +
                "Ch. ${loc.chapterIndex + 1}/${ctx.totalChapters} · $pct%",
        )
    }
    val page = (scrubbingTarget ?: ctx.currentVirtualPage).coerceIn(0, (ctx.totalVirtualPages - 1).coerceAtLeast(0))
    val pct = if (scrubbingTarget != null && ctx.totalVirtualPages > 1) {
        val chapterFrac = page.toFloat() / (ctx.totalVirtualPages - 1).toFloat()
        (((ctx.currentChapterIndex + chapterFrac) / ctx.totalChapters.coerceAtLeast(1)) * 100f)
            .roundToInt()
            .coerceIn(0, 100)
    } else {
        (ctx.overallProgressFraction * 100f).roundToInt().coerceIn(0, 100)
    }
    return HudDisplayState(
        chapterTitle = ctx.unitLabel,
        progressReadout = "Page ${page + 1} of ${ctx.totalVirtualPages} · " +
            "Ch. ${ctx.currentChapterIndex + 1}/${ctx.totalChapters} · $pct%",
    )
}
