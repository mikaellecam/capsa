package app.capsa.feature.reader.image

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.reader.image.components.PlaceElsewhereNotice
import app.capsa.feature.reader.image.components.ReaderPartControls
import app.capsa.feature.reader.image.components.WebtoonAutoScrollBadge
import app.capsa.feature.reader.image.components.WebtoonBottomHudSheet
import app.capsa.feature.reader.image.components.WebtoonStripCanvas
import app.capsa.feature.reader.image.components.WebtoonTopHud
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val SCROLL_PAUSE_MS = 300L

@Composable
fun WebtoonReaderScreen(
    workId: String,
    initialChapterIndex: Int = 0,
    repository: CapsaRepository,
    onBack: () -> Unit,
    onFollow: (() -> Unit)? = null,
) {
    val viewModel: WebtoonReaderViewModel = viewModel(
        key = "webtoon:$workId:$initialChapterIndex",
        factory = WebtoonReaderViewModel.factory(
            workId = workId,
            initialChapterIndex = initialChapterIndex,
            repository = repository,
            cacheDir = LocalContext.current.cacheDir,
        ),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = uiState.targetStrip.index)

    // The list keeps its distance in pixels when the strips change size, which is another place in the image.
    val viewportWidth by remember { derivedStateOf { listState.layoutInfo.viewportSize.width } }
    val syncRequest = Triple(uiState.scrollSyncToken, viewportWidth, uiState.sidePaddingDp)

    // Until the list reaches the place asked for, the one it shows is not one the reader chose.
    var syncedRequest by remember { mutableStateOf<Any?>(null) }
    val syncedToken = if (syncedRequest == syncRequest) uiState.scrollSyncToken else -1

    LaunchedEffect(syncRequest) {
        listState.scrollToPlace(uiState.targetStrip, uiState.stripCount)
        syncedRequest = syncRequest
    }

    LaunchedEffect(uiState.autoScrollPlaying, uiState.autoScrollSpeed, uiState.activeChapterId) {
        if (!uiState.autoScrollPlaying) return@LaunchedEffect
        val pxPerSecond = with(density) { (uiState.autoScrollSpeed * 115f).dp.toPx() }
        runAutoScrollLoop(
            listState = listState,
            pxPerSecond = pxPerSecond,
            onReachedEnd = viewModel::onPauseAutoScroll,
        )
    }

    val currentStripIndex by remember(uiState.stripCount) {
        derivedStateOf {
            listState.firstVisibleItemIndex.coerceIn(0, (uiState.stripCount - 1).coerceAtLeast(0))
        }
    }

    val episodeProgress by remember(uiState.stripCount) {
        derivedStateOf { computeEpisodeProgress(listState, uiState.stripCount) }
    }

    val reportProgress by rememberUpdatedState {
        viewModel.onProgressChanged(listState.place(uiState.stripCount), episodeProgress, syncedToken)
    }

    LaunchedEffect(
        currentStripIndex,
        episodeProgress >= 0.98f,
        uiState.activeChapterId,
        uiState.chapters.size,
        uiState.stripCount,
        syncedToken,
    ) {
        reportProgress()
        // Within a strip, the place is saved once scrolling pauses. The first value counts too: the list may have moved
        // since the line above.
        snapshotFlow { listState.place(uiState.stripCount) }.collectLatest {
            delay(SCROLL_PAUSE_MS)
            reportProgress()
        }
    }

    LifecycleStartEffect(viewModel) {
        viewModel.onScreenStarted()
        onStopOrDispose {
            reportProgress()
            viewModel.onScreenStopped()
        }
    }

    val progressPct = (episodeProgress * 100f).roundToInt().coerceIn(0, 100)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.readerCanvas),
    ) {
        WebtoonStripCanvas(
            uiState = uiState,
            listState = listState,
            onToggleHud = viewModel::onToggleHud,
            onRetryOpening = viewModel::onRetryOpening,
            onContinueNext = { viewModel.onContinueNextEpisode(onNoNextChapter = onBack) },
            onReplayEpisode = {
                viewModel.onPauseAutoScroll()
                coroutineScope.launch { listState.animateScrollToItem(0) }
            },
        )

        uiState.placeElsewhere?.let { place ->
            PlaceElsewhereNotice(
                place = place,
                onGo = viewModel::onGoToPlaceElsewhere,
                onDismiss = viewModel::onDismissPlaceElsewhere,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (uiState.brightnessDim > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = uiState.brightnessDim.coerceIn(0f, 0.75f))),
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = uiState.autoScrollPlaying && !uiState.hudVisible,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp),
        ) {
            WebtoonAutoScrollBadge(
                speed = uiState.autoScrollSpeed,
                onPause = viewModel::onPauseAutoScroll,
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = uiState.hudVisible,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            WebtoonTopHud(
                title = "${uiState.workTitle} · ${uiState.episodeTitle}",
                subtitle = uiState.subtitle,
                progressPct = progressPct,
                autoScrollPlaying = uiState.autoScrollPlaying,
                sheetExpanded = uiState.sheetExpanded,
                onBack = onBack,
                onFollow = onFollow,
                onToggleAutoScroll = viewModel::onToggleAutoScroll,
                onToggleSheet = viewModel::onToggleSheet,
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = uiState.hudVisible,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            WebtoonBottomHudSheet(
                currentStripIndex = currentStripIndex,
                stripCount = uiState.stripCount,
                progressPct = progressPct,
                sidePaddingDp = uiState.sidePaddingDp,
                autoScrollPlaying = uiState.autoScrollPlaying,
                autoScrollSpeed = uiState.autoScrollSpeed,
                brightnessDim = uiState.brightnessDim,
                sheetExpanded = uiState.sheetExpanded,
                chapters = uiState.chapters,
                activeChapterIndex = uiState.activeChapterIndex,
                onScrubStrip = { targetStrip ->
                    viewModel.onPauseAutoScroll()
                    val clamped = targetStrip.coerceIn(0, (uiState.stripCount - 1).coerceAtLeast(0))
                    coroutineScope.launch { listState.scrollToItem(clamped) }
                },
                onToggleAutoScroll = viewModel::onToggleAutoScroll,
                onAutoScrollSpeedChange = viewModel::onAutoScrollSpeedChange,
                onSidePaddingChange = viewModel::onSidePaddingChange,
                onBrightnessDimChange = viewModel::onBrightnessDimChange,
                onToggleSheet = viewModel::onToggleSheet,
                onSelectChapter = viewModel::onSelectChapter,
                partControls = {
                    if (uiState.canCutFile) {
                        val firstPage = uiState.realTiles.firstOrNull()?.pageIndex ?: 0
                        val currentPage = uiState.realTiles.getOrNull(currentStripIndex)?.pageIndex ?: firstPage
                        ReaderPartControls(
                            canStartHere = currentPage > firstPage,
                            canJoinPrevious = firstPage > 0,
                            onStartHere = { viewModel.onStartPartHere(currentStripIndex) },
                            onJoinPrevious = { viewModel.onJoinWithPrevious(currentStripIndex) },
                        )
                    }
                },
            )
        }
    }
}

private suspend fun LazyListState.scrollToPlace(place: StripPlace, stripCount: Int) {
    val index = place.index.coerceIn(0, (stripCount - 1).coerceAtLeast(0))
    scrollToItem(index)
    // Its height is only known once it is on screen.
    val height = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.size ?: return
    scrollToItem(index, (height * place.fraction).roundToInt())
}

private fun LazyListState.place(stripCount: Int): StripPlace {
    // Below the last strip there is only the end of the episode.
    if (firstVisibleItemIndex >= stripCount) return StripPlace((stripCount - 1).coerceAtLeast(0), 1f)
    return StripPlace(firstVisibleItemIndex, firstItemFraction())
}

/** How much of the first visible strip has scrolled past. */
private fun LazyListState.firstItemFraction(): Float {
    val first = layoutInfo.visibleItemsInfo.firstOrNull()?.takeIf { it.size > 0 } ?: return 0f
    return (-first.offset.toFloat() / first.size.toFloat()).coerceIn(0f, 1f)
}

private suspend fun runAutoScrollLoop(
    listState: LazyListState,
    pxPerSecond: Float,
    onReachedEnd: () -> Unit,
) {
    var lastFrameNanos = 0L
    var running = true
    while (running && currentCoroutineContext().isActive) {
        val frameNanos = withFrameNanos { it }
        if (lastFrameNanos != 0L) {
            val dtSeconds = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            val consumed = listState.scrollBy(pxPerSecond * dtSeconds)
            if (consumed < 0.25f && !listState.canScrollForward) {
                onReachedEnd()
                running = false
            }
        }
        lastFrameNanos = frameNanos
    }
}

private fun computeEpisodeProgress(listState: LazyListState, stripCount: Int): Float {
    if (stripCount <= 1) return 1f
    val layoutInfo = listState.layoutInfo
    val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()
    if (lastVisible != null && lastVisible.index >= stripCount) return 1f

    return ((listState.firstVisibleItemIndex.toFloat() + listState.firstItemFraction()) / stripCount.toFloat())
        .coerceIn(0f, 1f)
}
