package app.capsa.feature.reader.image

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Chapter
import app.capsa.core.model.MAX_WEB_SERIES_PROGRESS
import app.capsa.core.model.MangaDirection
import app.capsa.core.model.MangaLayoutMode
import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingSession
import app.capsa.core.model.SourceType
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import app.capsa.core.model.buildPageLocator
import app.capsa.core.model.computeResumeChapterIndex
import app.capsa.core.model.cutPart
import app.capsa.core.model.joinToPrevious
import app.capsa.core.model.overallProgress
import app.capsa.core.model.previousPartInFile
import app.capsa.core.model.savedFilePosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.math.abs

class MangaReaderViewModel(
    private val workId: String,
    initialChapterIndex: Int,
    private val repository: CapsaRepository,
    cacheDir: File,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        MangaReaderUiState(activeChapterIndex = initialChapterIndex.coerceAtLeast(0)),
    )
    val uiState: StateFlow<MangaReaderUiState> = _uiState.asStateFlow()

    private var autoResumeApplied = initialChapterIndex >= 0

    private var latestWork: Work? = null
    private var latestChapters: List<Chapter> = emptyList()
    private var latestSources: List<WorkSource>? = null
    private var areChaptersLoaded = false

    /** Files are opened one after the other: a quick second tap must not close the file the first one is opening. */
    private val fileMutex = Mutex()
    private val openFile = OpenComicFile(ServerComics(repository.preferencesStore.capsaServer, cacheDir))
    private var aheadJob: Job? = null
    private var pendingStart = PartStart.SAVED

    /** Turning back from a volume shows the end of the one before. That is not a place reached by reading it. */
    private var isAtEndByTurningBack = false
    private var lastInitializedChapterId: String? = null

    /** Null while the reader is off screen: time in the background or with the phone locked is not reading time. */
    private var sessionStartMs: Long? = null
    private var pagesTurnedInSession: Int = 0
    private var lastTrackedPage: Int = 0
    private var startedMarked = false
    private var highWaterProgress: Float = 0f
    private var maxWorkProgress: Float = 1f

    init {
        observeWorkAndChapters()
        observeSources()
        observePreferences()
        observeOtherDevices()
    }

    private fun observeWorkAndChapters() {
        viewModelScope.launch {
            repository.observeWork(workId).collect { work ->
                if (work != null) {
                    // In a new round the title was started again, here or on another device.
                    val isSameRound = work.readingRound == latestWork?.readingRound
                    highWaterProgress = maxOf(if (isSameRound) highWaterProgress else 0f, work.progressPercent)
                }
                latestWork = work
                recomputeDerivedState(syncPager = false)
            }
        }
        viewModelScope.launch {
            repository.observeChaptersForWork(workId).collect { chapters ->
                latestChapters = chapters
                areChaptersLoaded = true
                // Volumes can be added or cut while one is open, so the open one is found again by its id.
                val activeIndex = chapters.indexOfFirst { it.id == _uiState.value.activeChapterId }
                if (activeIndex >= 0) _uiState.update { it.copy(activeChapterIndex = activeIndex) }
                if (!autoResumeApplied && chapters.isNotEmpty()) {
                    autoResumeApplied = true
                    val resumeIdx = computeResumeChapterIndex(chapters)
                    _uiState.update { it.copy(activeChapterIndex = resumeIdx) }
                }
                recomputeDerivedState(syncPager = false)
                openActivePart()
            }
        }
    }

    private fun observeSources() {
        viewModelScope.launch {
            repository.observeSourcesForWork(workId).collect { sources ->
                maxWorkProgress =
                    if (sources.firstOrNull()?.sourceType == SourceType.WEB) MAX_WEB_SERIES_PROGRESS else 1f
                latestSources = sources
                openActivePart()
            }
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            repository.imageReaderPreferences.collect { prefs ->
                val layoutChanged = _uiState.value.prefs.layoutMode != prefs.layoutMode
                _uiState.update { it.copy(prefs = prefs) }
                recomputeDerivedState(syncPager = layoutChanged)
            }
        }
    }

    /** Shows the chapter at [index], once its file is open. Until then the current one stays on screen. */
    private suspend fun openActivePart(index: Int? = null, start: PartStart = PartStart.SAVED) = fileMutex.withLock {
        val sources = latestSources
        if (sources == null || !areChaptersLoaded) return@withLock
        val target = clampChapterIndex(index ?: _uiState.value.activeChapterIndex, latestChapters)
        val chapterId = latestChapters.getOrNull(target)?.id
        val source = sourceForPart(sources, latestChapters, latestChapters.getOrNull(target))
        if (openFile.mustWaitFor(source)) _uiState.update { it.copy(isOpening = true) }
        val previous = openFile.switchTo(source)
        if (index != null) {
            pendingStart = start
            lastInitializedChapterId = null
        }
        // The list can change while a file opens, and the chapter with it.
        val current = latestChapters.indexOfFirst { it.id == chapterId }.takeIf { it >= 0 } ?: target
        _uiState.update {
            it.copy(
                activeChapterIndex = current,
                archiveSource = openFile.archive,
                problem = openFile.problem,
                isOpening = false,
            )
        }
        recomputeDerivedState(syncPager = previous != null)
        previous?.close()
    }

    private fun recomputeDerivedState(syncPager: Boolean) {
        val current = _uiState.value
        val clampedChapterIndex = clampChapterIndex(current.activeChapterIndex, latestChapters)
        val activeChapter = latestChapters.getOrNull(clampedChapterIndex)
        val pages = openFile.pagesOf(activeChapter, latestChapters)
        val totalPages = pages.count()
        val spreads = buildMangaSpreads(totalPages, current.prefs.layoutMode)

        // The saved page can only be restored once the file is open and its length is known.
        val chapterChanged = totalPages > 0 && activeChapter?.id != lastInitializedChapterId
        val nextPageZeroBased = if (chapterChanged) {
            lastInitializedChapterId = activeChapter?.id
            val restored = when (pendingStart) {
                PartStart.SAVED -> resolveSavedPageZeroBased(activeChapter, pages)
                PartStart.BEGINNING -> 0
                PartStart.END -> totalPages - 1
            }
            isAtEndByTurningBack = pendingStart == PartStart.END
            pendingStart = PartStart.SAVED
            lastTrackedPage = restored
            restored
        } else {
            current.currentPageZeroBased.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        }

        val targetSpread = findSpreadIndexForPage(spreads, nextPageZeroBased)
        val shouldSyncPager = syncPager || chapterChanged

        _uiState.update { state ->
            state.copy(
                workTitle = latestWork?.title ?: "Untitled Manga",
                chapterTitle = activeChapter?.title ?: latestWork?.currentChapterLabel ?: "Chapter 1",
                chapters = latestChapters,
                activeChapterIndex = clampedChapterIndex,
                activeChapterId = activeChapter?.id,
                totalPages = totalPages,
                firstPageInFile = pages.first,
                canCutFile = openFile.canCut(activeChapter),
                spreads = spreads,
                currentPageZeroBased = nextPageZeroBased,
                targetSpreadIndex = targetSpread,
                pagerSyncToken = if (shouldSyncPager) state.pagerSyncToken + 1 else state.pagerSyncToken,
            )
        }
    }

    /** [syncToken] is the last restore request the pager has carried out; until it is current, its page is stale. */
    fun onSpreadSettled(spreadIndex: Int, syncToken: Int) {
        val state = _uiState.value
        if (syncToken != state.pagerSyncToken) return
        val spread = state.spreads.getOrNull(spreadIndex) ?: return
        val newPageIdx = spread.firstPageIndex
        if (spreadIndex > state.targetSpreadIndex) markStarted()
        if (newPageIdx != lastTrackedPage) {
            if (spreadIndex != state.targetSpreadIndex) isAtEndByTurningBack = false
            pagesTurnedInSession += abs(newPageIdx - lastTrackedPage).coerceAtLeast(1)
            lastTrackedPage = newPageIdx
        }

        _uiState.update {
            it.copy(
                currentPageZeroBased = newPageIdx,
                targetSpreadIndex = spreadIndex,
                activeZoomScale = 1f,
            )
        }
        if (!isAtEndByTurningBack) persistProgress(state, spread)
        loadAhead(state.firstPageInFile + spread.lastPageNumber - 1)
    }

    private fun observeOtherDevices() {
        viewModelScope.launch {
            repository.placesFromElsewhere.collect { place ->
                if (place.workId == workId) _uiState.update { it.copy(placeElsewhere = place) }
            }
        }
    }

    /** Never moves by itself: the reader may be in the middle of a page. */
    fun onGoToPlaceElsewhere() {
        val place = _uiState.value.placeElsewhere ?: return
        onDismissPlaceElsewhere()
        viewModelScope.launch {
            // Pages turned since it arrived have taken its place.
            repository.updateChapterProgress(place.id, place.currentPage, place.isRead, place.progressLocator)
            latestChapters = repository.getChaptersForWork(workId)
            val index = latestChapters.indexOfFirst { it.id == place.id }
            if (index >= 0) openActivePart(index)
        }
    }

    fun onDismissPlaceElsewhere() = _uiState.update { it.copy(placeElsewhere = null) }

    /** Tries again to open a file that the server could not give. */
    fun onRetryOpening() {
        viewModelScope.launch { openActivePart() }
    }

    /** [page] counts from the start of the file. */
    private fun loadAhead(page: Int) {
        val next = latestChapters.getOrNull(_uiState.value.activeChapterIndex + 1)
        val nextSource = next?.let { sourceForPart(latestSources.orEmpty(), latestChapters, it) }
        aheadJob?.cancel()
        aheadJob = viewModelScope.launch { openFile.loadAhead(page, nextSource) }
    }

    private fun markStarted() {
        if (startedMarked) return
        startedMarked = true
        viewModelScope.launch { repository.markWorkStarted(workId) }
    }

    private fun persistProgress(state: MangaReaderUiState, spread: MangaSpread) {
        val totalPages = state.totalPages.coerceAtLeast(1)
        val pageNumber = spread.lastPageNumber.coerceIn(1, totalPages)
        val chapterFraction = pageNumber.toFloat() / totalPages.toFloat()
        val chapter = latestChapters.getOrNull(state.activeChapterIndex)
        val overallFraction = if (latestChapters.isNotEmpty()) {
            overallProgress(latestChapters, state.activeChapterIndex, chapterFraction)
                .coerceIn(0f, maxWorkProgress)
        } else {
            chapterFraction.coerceIn(0f, 1f)
        }
        val chapterLabel = chapter?.title ?: latestWork?.currentChapterLabel ?: "Chapter 1"
        val shouldUpdateWork = overallFraction > highWaterProgress
        if (shouldUpdateWork) {
            highWaterProgress = overallFraction
        }
        viewModelScope.launch {
            if (chapter != null) {
                repository.updateChapterProgress(
                    chapterId = chapter.id,
                    currentPage = pageNumber,
                    isRead = chapter.isRead || pageNumber >= totalPages,
                    progressLocator = buildPageLocator(
                        page = state.firstPageInFile + pageNumber - 1,
                        pageCount = state.archiveSource?.pages?.size ?: totalPages,
                    ),
                )
            }
            if (shouldUpdateWork) {
                repository.updateWorkProgress(
                    workId = workId,
                    progressPercent = overallFraction,
                    chapterLabel = chapterLabel,
                )
            }
        }
    }

    fun onToggleHud() {
        _uiState.update { state ->
            val nextVisible = !state.hudVisible
            state.copy(
                hudVisible = nextVisible,
                sheetExpanded = if (nextVisible) state.sheetExpanded else false,
            )
        }
    }

    fun onToggleSheet() {
        _uiState.update { it.copy(sheetExpanded = !it.sheetExpanded) }
    }

    fun onZoomChanged(scale: Float) {
        _uiState.update { it.copy(activeZoomScale = scale) }
    }

    fun onResetZoom() {
        _uiState.update { it.copy(zoomResetToken = it.zoomResetToken + 1, activeZoomScale = 1f) }
    }

    fun onBrightnessDimChange(dim: Float) {
        _uiState.update { it.copy(brightnessDim = dim.coerceIn(0f, 0.75f)) }
    }

    fun onSelectDirection(direction: MangaDirection) {
        viewModelScope.launch {
            repository.preferencesStore.updateImageReader { it.copy(direction = direction) }
        }
    }

    fun onSelectLayoutMode(layoutMode: MangaLayoutMode) {
        viewModelScope.launch {
            repository.preferencesStore.updateImageReader { it.copy(layoutMode = layoutMode) }
        }
    }

    fun onToggleAutoCrop(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesStore.updateImageReader { it.copy(autoCropMargins = enabled) }
        }
    }

    fun onSelectChapter(index: Int) {
        if (index != _uiState.value.activeChapterIndex) selectChapter(index)
    }

    fun onAdvanceChapterIfAvailable() = selectChapter(_uiState.value.activeChapterIndex + 1)

    /** Turning back from the first page leads to the last page of the chapter before. */
    fun onPreviousChapterIfAvailable() = selectChapter(_uiState.value.activeChapterIndex - 1, atEnd = true)

    private fun selectChapter(index: Int, atEnd: Boolean = false) {
        val target = latestChapters.getOrNull(index) ?: return
        val start = when {
            atEnd -> PartStart.END
            // One that was finished is being read again.
            target.isRead -> PartStart.BEGINNING
            else -> PartStart.SAVED
        }
        viewModelScope.launch {
            openActivePart(index, start)
            onResetZoom()
        }
    }

    /** Starts a new volume at page [filePage] of the file, [positionsBefore] pages or strips into the open one. */
    private fun cutActivePart(filePage: Int, positionsBefore: Int) {
        val part = latestChapters.getOrNull(_uiState.value.activeChapterIndex)?.takeIf(openFile::canCut) ?: return
        val pageCount = openFile.pagesOf(part, latestChapters).count()
        val changed = cutPart(part, latestChapters, filePage, pageCount, positionsBefore)
        val added = changed.getOrNull(1) ?: return
        viewModelScope.launch {
            repository.upsertChapters(changed)
            showChangedParts(openId = added.id)
        }
    }

    private suspend fun showChangedParts(openId: String) {
        latestChapters = repository.getChaptersForWork(workId)
        openActivePart(latestChapters.indexOfFirst { it.id == openId })
    }

    fun onStartPartHere() {
        val state = _uiState.value
        cutActivePart(state.firstPageInFile + state.currentPageZeroBased, state.currentPageZeroBased)
    }

    fun onJoinWithPrevious() {
        val state = _uiState.value
        val part = latestChapters.getOrNull(state.activeChapterIndex)?.takeIf(openFile::canCut) ?: return
        val previous = previousPartInFile(part, latestChapters) ?: return
        val pagesInPrevious = openFile.pagesOf(previous, latestChapters).count()
        val changed = joinToPrevious(
            previous = previous.copy(pageCount = pagesInPrevious),
            part = part.copy(pageCount = state.totalPages, currentPage = state.currentPageZeroBased + 1),
            parts = latestChapters,
            positionsInPrevious = pagesInPrevious,
        )
        viewModelScope.launch {
            repository.joinParts(changed, removedId = part.id)
            showChangedParts(openId = previous.id)
        }
    }

    fun onScreenStarted() {
        sessionStartMs = System.currentTimeMillis()
    }

    fun onScreenStopped() {
        recordSession()
    }

    override fun onCleared() {
        recordSession()
        _uiState.value.archiveSource?.close()
        super.onCleared()
    }

    private fun recordSession() {
        val startMs = sessionStartMs ?: return
        sessionStartMs = null
        if (_uiState.value.totalPages <= 0) return
        val endMs = System.currentTimeMillis()
        val durationSec = ((endMs - startMs) / 1000L).coerceAtLeast(1L)
        val pagesTurned = pagesTurnedInSession
        pagesTurnedInSession = 0
        if (durationSec < 2L && pagesTurned <= 0) return

        val session = ReadingSession(
            workId = workId,
            mediaType = latestWork?.mediaType ?: MediaType.MANGA,
            startedAt = startMs,
            endedAt = endMs,
            durationSeconds = durationSec,
            pagesOrPercentDelta = pagesTurned.toFloat(),
        )
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { repository.recordSession(session) }
        }
    }

    companion object {
        fun factory(
            workId: String,
            initialChapterIndex: Int,
            repository: CapsaRepository,
            cacheDir: File,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MangaReaderViewModel(
                    workId = workId,
                    initialChapterIndex = initialChapterIndex,
                    repository = repository,
                    cacheDir = cacheDir,
                ) as T
            }
        }
    }
}

private fun clampChapterIndex(activeIndex: Int, chapters: List<Chapter>): Int {
    return if (chapters.isNotEmpty() && activeIndex >= chapters.size) {
        chapters.lastIndex
    } else {
        activeIndex.coerceAtLeast(0)
    }
}

/** Counted from the first of [pages], the ones of the chapter in its file. */
private fun resolveSavedPageZeroBased(activeChapter: Chapter?, pages: IntRange): Int {
    val inFile = activeChapter?.savedFilePosition()?.page
    if (inFile != null && inFile in pages) return inFile - pages.first
    val saved = (activeChapter?.currentPage ?: 0) - 1
    return saved.coerceIn(0, (pages.count() - 1).coerceAtLeast(0))
}
