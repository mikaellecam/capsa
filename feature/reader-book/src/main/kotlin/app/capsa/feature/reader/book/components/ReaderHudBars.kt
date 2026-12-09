package app.capsa.feature.reader.book.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val BookmarkAmberColor = Color(0xFFD4AF6A)

@Composable
internal fun ReaderTopBar(
    bookTitle: String,
    isBookmarked: Boolean,
    palette: ReaderChromePalette,
    onBack: () -> Unit,
    onOpenToc: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.overviewBg)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to library",
                    tint = palette.onSurface,
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            ) {
                Text(
                    text = bookTitle,
                    color = palette.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = palette.muted,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = "Offline Sandbox",
                        color = palette.muted,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        maxLines = 1,
                    )
                }
            }

            IconButton(onClick = onOpenToc, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                    contentDescription = "Table of Contents",
                    tint = palette.onSurface,
                )
            }

            IconButton(onClick = onToggleBookmark, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = if (isBookmarked) {
                        Icons.Rounded.Bookmark
                    } else {
                        Icons.Outlined.BookmarkBorder
                    },
                    contentDescription = if (isBookmarked) "Remove bookmark" else "Add bookmark",
                    tint = if (isBookmarked) BookmarkAmberColor else palette.onSurface,
                )
            }

            IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Ebook reading settings",
                    tint = palette.onSurface,
                )
            }
        }
    }
}

@Composable
internal fun ReaderBottomHud(
    unitLabel: String,
    isPdf: Boolean,
    currentChapterIndex: Int,
    totalChapters: Int,
    currentVirtualPage: Int,
    totalVirtualPages: Int,
    overallProgressFraction: Float,
    palette: ReaderChromePalette,
    onSeekPage: (Int) -> Unit,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenAnnotations: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pct = (overallProgressFraction * 100f).roundToInt().coerceIn(0, 100)
    val sliderIndex = if (isPdf) currentChapterIndex else currentVirtualPage
    val sliderTotal = if (isPdf) totalChapters else totalVirtualPages
    val progressLabel = buildProgressReadout(
        isPdf = isPdf,
        currentChapterIndex = currentChapterIndex,
        totalChapters = totalChapters,
        currentVirtualPage = currentVirtualPage,
        totalVirtualPages = totalVirtualPages,
        pct = pct,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.overviewBg)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AnimatedContent(
            targetState = unitLabel to progressLabel,
            transitionSpec = {
                fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(130))
            },
            label = "bottom_hud_chapter_readout",
        ) { (chapterTitle, readout) ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = chapterTitle,
                    color = palette.onSurface,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = readout,
                    color = palette.muted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (sliderTotal > 1) {
                Slider(
                    value = sliderIndex.coerceIn(0, sliderTotal - 1).toFloat(),
                    onValueChange = { onSeekPage(it.roundToInt()) },
                    valueRange = 0f..(sliderTotal - 1).toFloat(),
                    steps = if (sliderTotal <= 30) (sliderTotal - 2).coerceAtLeast(0) else 0,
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
            HudIconLabelButton(
                label = "Appearance",
                contentDescription = "Appearance, typeface, theme and spacing",
                icon = Icons.Rounded.Tune,
                palette = palette,
                onClick = onOpenAppearance,
            )
            HudIconLabelButton(
                label = "Notes",
                contentDescription = "Highlights and notes",
                icon = Icons.Rounded.Bookmarks,
                palette = palette,
                onClick = onOpenAnnotations,
            )
        }
    }
}

private fun buildProgressReadout(
    isPdf: Boolean,
    currentChapterIndex: Int,
    totalChapters: Int,
    currentVirtualPage: Int,
    totalVirtualPages: Int,
    pct: Int,
): String {
    if (isPdf) return "Page ${currentChapterIndex + 1} of $totalChapters · $pct%"
    val pagePart = "Page ${currentVirtualPage + 1} of $totalVirtualPages"
    val chapterPart = "Ch. ${currentChapterIndex + 1}/$totalChapters"
    return "$pagePart · $chapterPart · $pct%"
}
