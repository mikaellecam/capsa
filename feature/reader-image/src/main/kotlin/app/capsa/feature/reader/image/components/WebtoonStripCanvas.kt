package app.capsa.feature.reader.image.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.reader.image.ComicArchivePageSource
import app.capsa.feature.reader.image.ComicStripTile
import app.capsa.feature.reader.image.WebtoonReaderUiState
import java.util.Locale

@Composable
internal fun WebtoonStripCanvas(
    uiState: WebtoonReaderUiState,
    listState: LazyListState,
    onToggleHud: () -> Unit,
    onContinueNext: () -> Unit,
    onReplayEpisode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeArchive = uiState.archiveSource
    if (activeArchive == null || uiState.realTiles.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures(onTap = { onToggleHud() }) }
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val colors = LocalCapsaColors.current
                Text(
                    text = "No Local Strip Archive Linked",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Link a local CBZ archive from Work Details to read continuous strips here.",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(0.dp),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onToggleHud() })
            },
    ) {
        itemsIndexed(
            items = uiState.realTiles,
            key = { _, tile -> tile.id },
        ) { _, tile ->
            RealWebtoonTileStrip(
                tile = tile,
                archiveSource = activeArchive,
                sidePaddingDp = uiState.sidePaddingDp,
            )
        }

        item(key = "end_of_episode_footer_${uiState.activeChapterId ?: uiState.activeChapterIndex}") {
            EndOfEpisodeFooter(
                episodeTitle = uiState.episodeTitle,
                nextEpisodeTitle = uiState.nextEpisodeTitle,
                onContinueNext = onContinueNext,
                onReplayEpisode = onReplayEpisode,
            )
        }
    }
}

@Composable
internal fun WebtoonAutoScrollBadge(
    speed: Float,
    onPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colors.surface.copy(alpha = 0.90f))
            .border(1.dp, colors.borderStrong, RoundedCornerShape(999.dp))
            .clickable(onClick = onPause)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Pause,
            contentDescription = "Pause auto-scroll",
            tint = colors.accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = String.format(Locale.ROOT, "%.1fx", speed),
            color = colors.onSurface,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun RealWebtoonTileStrip(
    tile: ComicStripTile,
    archiveSource: ComicArchivePageSource,
    sidePaddingDp: Int,
) {
    val colors = LocalCapsaColors.current
    val density = LocalDensity.current
    val maxWidthPx = with(density) { 480.dp.roundToPx().coerceIn(900, 1800) }

    val decodedState by produceState<Pair<Boolean, Bitmap?>>(
        initialValue = true to null,
        key1 = archiveSource,
        key2 = tile.id,
    ) {
        val bmp = archiveSource.decodeTile(tile = tile, maxWidthPx = maxWidthPx)
        value = false to bmp
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = sidePaddingDp.dp)
            .aspectRatio(tile.aspectRatio, matchHeightConstraintsFirst = false)
            .background(colors.readerCanvas),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = decodedState.second
        when {
            decodedState.first -> {
                CircularProgressIndicator(
                    color = colors.accent.copy(alpha = 0.7f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(22.dp),
                )
            }
            bitmap != null && !bitmap.isRecycled -> {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Strip ${tile.pageIndex + 1} tile ${tile.tileIndex + 1}",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.surfaceLow),
                )
            }
        }
    }
}

@Composable
private fun EndOfEpisodeFooter(
    episodeTitle: String,
    nextEpisodeTitle: String?,
    onContinueNext: () -> Unit,
    onReplayEpisode: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val cardShape = RoundedCornerShape(20.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.readerCanvas)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(colors.surface)
                .border(1.dp, colors.borderStrong, cardShape)
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.accent.copy(alpha = 0.14f))
                    .border(1.dp, colors.accent.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(22.dp),
                )
            }

            Text(
                text = "END OF EPISODE",
                color = colors.muted,
                style = MaterialTheme.typography.labelMedium,
            )

            Text(
                text = episodeTitle,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )

            if (nextEpisodeTitle != null) {
                Text(
                    text = "Up next: $nextEpisodeTitle",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.accent)
                    .clickable(onClick = onContinueNext)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (nextEpisodeTitle != null) {
                        "Continue to Next Episode"
                    } else {
                        "Return to Library"
                    },
                    color = colors.onAccent,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(18.dp),
                )
            }

            Box(
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onReplayEpisode)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Scroll back to top",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
