package app.capsa.feature.reader.image.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.MangaDirection
import app.capsa.feature.reader.image.MangaReaderUiState
import app.capsa.feature.reader.image.MangaSpread
import kotlin.math.roundToInt

@Composable
internal fun MangaPagerCanvas(
    uiState: MangaReaderUiState,
    pagerState: PagerState,
    onZoomChanged: (Int, Float) -> Unit,
    onToggleHud: () -> Unit,
    onRetryOpening: () -> Unit,
    onNavigateNext: () -> Unit,
    onNavigatePrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.isOpening) {
        ReaderOpeningIndicator(modifier.fillMaxSize())
        return
    }
    if (uiState.problem != null) {
        ReaderProblemNotice(uiState.problem, onRetryOpening, onToggleHud, modifier.fillMaxSize())
        return
    }
    if (uiState.archiveSource == null || uiState.spreads.isEmpty()) {
        EmptyMangaArchiveNotice(
            onToggleHud = onToggleHud,
            modifier = modifier.fillMaxSize(),
        )
        return
    }
    HorizontalPager(
        state = pagerState,
        reverseLayout = uiState.isRtl,
        userScrollEnabled = uiState.activeZoomScale <= 1.02f,
        beyondViewportPageCount = 1,
        key = { idx -> "${uiState.activeChapterId ?: "archive"}:${uiState.prefs.layoutMode}:$idx" },
        modifier = modifier.fillMaxSize(),
    ) { spreadIndex ->
        val spread = uiState.spreads.getOrNull(spreadIndex) ?: return@HorizontalPager
        ZoomableMangaSpreadViewport(
            spread = spread,
            uiState = uiState,
            onZoomChanged = { scale -> onZoomChanged(spreadIndex, scale) },
            onToggleHud = onToggleHud,
            onNavigateNext = onNavigateNext,
            onNavigatePrevious = onNavigatePrevious,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun MangaZoomResetBadge(
    zoomScale: Float,
    onResetZoom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colors.surface.copy(alpha = 0.88f))
            .border(1.dp, colors.borderStrong, RoundedCornerShape(999.dp))
            .clickable(onClick = onResetZoom)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.RestartAlt,
            contentDescription = "Reset zoom",
            tint = colors.onSurface,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = "${(zoomScale * 100).roundToInt()}%",
            color = colors.onSurface,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun ZoomableMangaSpreadViewport(
    spread: MangaSpread,
    uiState: MangaReaderUiState,
    onZoomChanged: (Float) -> Unit,
    onToggleHud: () -> Unit,
    onNavigateNext: () -> Unit,
    onNavigatePrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var targetScale by remember(spread, uiState.zoomResetToken) { mutableFloatStateOf(1f) }
    var panOffset by remember(spread, uiState.zoomResetToken) { mutableStateOf(Offset.Zero) }
    val animatedScale by animateFloatAsState(targetScale, tween(140), label = "mangaZoomScale")

    LaunchedEffect(targetScale) { onZoomChanged(targetScale) }

    val direction = uiState.prefs.direction
    val autoCrop = uiState.prefs.autoCropMargins
    val displayIndices = remember(spread, direction) { orderedSpreadPageIndices(spread, direction) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .mangaTapGestures(
                spread = spread,
                direction = direction,
                resetToken = uiState.zoomResetToken,
                getScale = { targetScale },
                onScaleAndPan = { scale, offset ->
                    targetScale = scale
                    panOffset = offset
                },
                onToggleHud = onToggleHud,
                onNavigateNext = onNavigateNext,
                onNavigatePrevious = onNavigatePrevious,
            )
            .mangaPinchPanGestures(
                spread = spread,
                resetToken = uiState.zoomResetToken,
                getScale = { targetScale },
                getPan = { panOffset },
                onTransform = { scale, offset ->
                    targetScale = scale
                    panOffset = offset
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = animatedScale
                    scaleY = animatedScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
                .padding(horizontal = if (autoCrop) 0.dp else 8.dp, vertical = if (autoCrop) 0.dp else 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            SpreadPageRow(displayIndices = displayIndices, uiState = uiState)
        }
    }
}

@Composable
private fun SpreadPageRow(
    displayIndices: List<Int>,
    uiState: MangaReaderUiState,
) {
    val autoCrop = uiState.prefs.autoCropMargins
    if (displayIndices.size == 1) {
        MangaPageSurface(
            pageIndex = displayIndices[0],
            uiState = uiState,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(if (autoCrop) 0.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            displayIndices.forEach { pageIdx ->
                MangaPageSurface(
                    pageIndex = pageIdx,
                    uiState = uiState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun MangaPageSurface(
    pageIndex: Int,
    uiState: MangaReaderUiState,
    modifier: Modifier = Modifier,
) {
    val archiveSource = uiState.archiveSource
    val pageInFile = uiState.firstPageInFile + pageIndex
    val autoCrop = uiState.prefs.autoCropMargins
    if (archiveSource == null) {
        EmptyMangaArchiveNotice(onToggleHud = {}, modifier = modifier)
        return
    }

    val colors = LocalCapsaColors.current
    val density = LocalDensity.current
    val targetMaxDimPx = with(density) { 960.dp.roundToPx().coerceIn(1400, 2400) }
    var attempt by remember(archiveSource, pageInFile) { mutableIntStateOf(0) }
    val decodedState by produceState<Pair<Boolean, Bitmap?>>(
        initialValue = true to null,
        archiveSource,
        pageInFile,
        autoCrop,
        attempt,
    ) {
        if (value.second == null) value = true to null
        value = false to archiveSource.decodePage(pageInFile, targetMaxDimPx, autoCrop)
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val bitmap = decodedState.second
        when {
            decodedState.first -> CircularProgressIndicator(
                color = colors.accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(28.dp),
            )
            bitmap != null && !bitmap.isRecycled -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            archiveSource.isStreamed -> ReaderPageProblem(
                message = "Page ${pageIndex + 1} could not be loaded",
                onRetry = { attempt++ },
            )
            else -> Text(
                text = "Unable to decode page ${pageIndex + 1}",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun EmptyMangaArchiveNotice(
    onToggleHud: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Box(
        modifier = modifier
            .clickable(onClick = onToggleHud)
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "No Local Archive Linked",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Link a local CBZ comic archive from Work Details to read pages here.",
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun Modifier.mangaTapGestures(
    spread: MangaSpread,
    direction: MangaDirection,
    resetToken: Int,
    getScale: () -> Float,
    onScaleAndPan: (Float, Offset) -> Unit,
    onToggleHud: () -> Unit,
    onNavigateNext: () -> Unit,
    onNavigatePrevious: () -> Unit,
): Modifier = pointerInput(spread, direction, resetToken) {
    detectTapGestures(
        onDoubleTap = { tapOffset ->
            if (getScale() > 1.05f) {
                onScaleAndPan(1f, Offset.Zero)
            } else {
                val newScale = 2.25f
                onScaleAndPan(newScale, computeDoubleTapPanOffset(tapOffset, size, newScale))
            }
        },
        onTap = { tapOffset ->
            dispatchMangaTapZone(
                relX = tapOffset.x / size.width.toFloat().coerceAtLeast(1f),
                isUnzoomed = getScale() <= 1.02f,
                direction = direction,
                onNavigateNext = onNavigateNext,
                onNavigatePrevious = onNavigatePrevious,
                onToggleHud = onToggleHud,
            )
        },
    )
}

private fun Modifier.mangaPinchPanGestures(
    spread: MangaSpread,
    resetToken: Int,
    getScale: () -> Float,
    getPan: () -> Offset,
    onTransform: (Float, Offset) -> Unit,
): Modifier = pointerInput(spread, resetToken) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            val currentScale = getScale()
            if (pressedCount >= 2 || currentScale > 1.02f) {
                val newScale = (currentScale * event.calculateZoom()).coerceIn(1f, 4f)
                val nextPan = clampPanOffset(getPan(), event.calculatePan(), size, newScale)
                onTransform(newScale, nextPan)
                event.changes.forEach { change -> if (change.pressed) change.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}

private fun dispatchMangaTapZone(
    relX: Float,
    isUnzoomed: Boolean,
    direction: MangaDirection,
    onNavigateNext: () -> Unit,
    onNavigatePrevious: () -> Unit,
    onToggleHud: () -> Unit,
) {
    val isRtl = direction == MangaDirection.RTL
    when {
        isUnzoomed && relX < 0.26f -> if (isRtl) onNavigateNext() else onNavigatePrevious()
        isUnzoomed && relX > 0.74f -> if (isRtl) onNavigatePrevious() else onNavigateNext()
        else -> onToggleHud()
    }
}

private fun computeDoubleTapPanOffset(tapOffset: Offset, viewportSize: IntSize, newScale: Float): Offset {
    val maxOffsetX = (viewportSize.width * (newScale - 1f)) / 2f
    val maxOffsetY = (viewportSize.height * (newScale - 1f)) / 2f
    val desiredX = (viewportSize.width / 2f - tapOffset.x) * (newScale - 1f)
    val desiredY = (viewportSize.height / 2f - tapOffset.y) * (newScale - 1f)
    return Offset(desiredX.coerceIn(-maxOffsetX, maxOffsetX), desiredY.coerceIn(-maxOffsetY, maxOffsetY))
}

private fun clampPanOffset(current: Offset, delta: Offset, viewportSize: IntSize, scale: Float): Offset {
    if (scale <= 1.02f) return Offset.Zero
    val maxOffsetX = (viewportSize.width * (scale - 1f)) / 2f
    val maxOffsetY = (viewportSize.height * (scale - 1f)) / 2f
    return Offset(
        x = (current.x + delta.x).coerceIn(-maxOffsetX, maxOffsetX),
        y = (current.y + delta.y).coerceIn(-maxOffsetY, maxOffsetY),
    )
}

private fun orderedSpreadPageIndices(spread: MangaSpread, direction: MangaDirection): List<Int> {
    val second = spread.secondPageIndex
    return when {
        second == null -> listOf(spread.firstPageIndex)
        direction == MangaDirection.RTL -> listOf(second, spread.firstPageIndex)
        else -> listOf(spread.firstPageIndex, second)
    }
}
