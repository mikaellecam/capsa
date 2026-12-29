package app.capsa.feature.reader.image

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.reader.image.components.MangaBottomHudSheet
import app.capsa.feature.reader.image.components.MangaPagerCanvas
import app.capsa.feature.reader.image.components.MangaTopHud
import app.capsa.feature.reader.image.components.MangaZoomResetBadge
import app.capsa.feature.reader.image.components.PlaceElsewhereNotice
import app.capsa.feature.reader.image.components.ReaderPartControls
import kotlinx.coroutines.launch

@Composable
fun MangaReaderScreen(
    workId: String,
    initialChapterIndex: Int = 0,
    repository: CapsaRepository,
    onBack: () -> Unit,
    onFollow: (() -> Unit)? = null,
) {
    val viewModel: MangaReaderViewModel = viewModel(
        key = "manga:$workId:$initialChapterIndex",
        factory = MangaReaderViewModel.factory(
            workId = workId,
            initialChapterIndex = initialChapterIndex,
            repository = repository,
            cacheDir = LocalContext.current.cacheDir,
        ),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current
    val coroutineScope = rememberCoroutineScope()

    val pagerState = rememberPagerState(
        initialPage = uiState.targetSpreadIndex,
        pageCount = { uiState.spreads.size.coerceAtLeast(1) },
    )

    // Until the pager reaches the restored page, the page it shows is not one the reader chose.
    var syncedToken by remember { mutableIntStateOf(-1) }
    val syncToken = uiState.pagerSyncToken
    val syncTarget = uiState.targetSpreadIndex

    LaunchedEffect(syncToken, uiState.spreads.size) {
        val maxIdx = (uiState.spreads.size - 1).coerceAtLeast(0)
        val target = syncTarget.coerceIn(0, maxIdx)
        if (pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
        syncedToken = syncToken
    }

    LaunchedEffect(pagerState.currentPage, uiState.spreads, uiState.activeChapterId, syncedToken) {
        viewModel.onSpreadSettled(pagerState.currentPage, syncedToken)
    }

    LifecycleStartEffect(viewModel) {
        viewModel.onScreenStarted()
        onStopOrDispose { viewModel.onScreenStopped() }
    }

    val pageCounterText = uiState.pageCounterText(pagerState.currentPage)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.readerCanvas),
    ) {
        MangaPagerCanvas(
            uiState = uiState,
            pagerState = pagerState,
            onZoomChanged = { spreadIndex, scale ->
                if (spreadIndex == pagerState.currentPage) {
                    viewModel.onZoomChanged(scale)
                }
            },
            onToggleHud = viewModel::onToggleHud,
            onRetryOpening = viewModel::onRetryOpening,
            onNavigateNext = {
                val next = pagerState.currentPage + 1
                if (next < uiState.spreads.size) {
                    coroutineScope.launch { pagerState.animateScrollToPage(next) }
                } else {
                    viewModel.onAdvanceChapterIfAvailable()
                }
            },
            onNavigatePrevious = {
                val prev = pagerState.currentPage - 1
                if (prev >= 0) {
                    coroutineScope.launch { pagerState.animateScrollToPage(prev) }
                } else {
                    viewModel.onPreviousChapterIfAvailable()
                }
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
            visible = uiState.activeZoomScale > 1.05f && !uiState.hudVisible,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp),
        ) {
            MangaZoomResetBadge(
                zoomScale = uiState.activeZoomScale,
                onResetZoom = viewModel::onResetZoom,
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = uiState.hudVisible,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            MangaTopHud(
                title = "${uiState.workTitle} · ${uiState.chapterTitle}",
                subtitle = uiState.subtitle,
                pageCounterText = pageCounterText,
                sheetExpanded = uiState.sheetExpanded,
                onBack = onBack,
                onFollow = onFollow,
                onToggleSheet = viewModel::onToggleSheet,
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = uiState.hudVisible,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            MangaBottomHudSheet(
                currentSpreadIndex = pagerState.currentPage,
                spreadCount = uiState.spreads.size,
                pageCounterText = pageCounterText,
                prefs = uiState.prefs,
                brightnessDim = uiState.brightnessDim,
                sheetExpanded = uiState.sheetExpanded,
                chapters = uiState.chapters,
                activeChapterIndex = uiState.activeChapterIndex,
                onScrubSpread = { targetIndex ->
                    val maxIdx = (uiState.spreads.size - 1).coerceAtLeast(0)
                    val clamped = targetIndex.coerceIn(0, maxIdx)
                    coroutineScope.launch { pagerState.scrollToPage(clamped) }
                },
                onToggleSheet = viewModel::onToggleSheet,
                onSelectDirection = viewModel::onSelectDirection,
                onSelectLayoutMode = viewModel::onSelectLayoutMode,
                onToggleAutoCrop = viewModel::onToggleAutoCrop,
                onBrightnessDimChange = viewModel::onBrightnessDimChange,
                onSelectChapter = viewModel::onSelectChapter,
                partControls = {
                    if (uiState.canCutFile) {
                        ReaderPartControls(
                            canStartHere = uiState.currentPageZeroBased > 0,
                            canJoinPrevious = uiState.firstPageInFile > 0,
                            onStartHere = viewModel::onStartPartHere,
                            onJoinPrevious = viewModel::onJoinWithPrevious,
                        )
                    }
                },
            )
        }
    }
}
