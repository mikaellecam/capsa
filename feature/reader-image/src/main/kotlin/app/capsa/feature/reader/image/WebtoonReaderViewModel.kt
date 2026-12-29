package app.capsa.feature.reader.image

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Chapter
import app.capsa.core.model.ImageReaderPreferences
import app.capsa.core.model.MAX_WEB_SERIES_PROGRESS
import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingSession
import app.capsa.core.model.SourceType
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import app.capsa.core.model.buildStripLocator
import app.capsa.core.model.computeResumeChapterIndex
import app.capsa.core.model.cutPart
import app.capsa.core.model.joinToPrevious
import app.capsa.core.model.overallProgress
import app.capsa.core.model.previousPartInFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class WebtoonReaderViewModel(
    private val workId: String,
    initialChapterIndex: Int,
    private val repository: CapsaRepository,
    cacheDir: File,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        WebtoonReaderUiState(activeChapterIndex = initialChapterIndex.coerceAtLeast(0)),
    )
    val uiState: StateFlow<WebtoonReaderUiState> = _uiState.asStateFlow()

    private var autoResumeApplied = initialChapterIndex >= 0

    private var latestWork: Work? = null
    private var latestChapters: List<Chapter> = emptyList()
    private var latestSources: List<WorkSource>? = null
    private var areChaptersLoaded = false

    /** Files are opened one after the other: a quick second tap must not close the file the first one is opening. */
    private val fileMutex = Mutex()
    private val openFile = OpenComicFile(ServerComics(repository.preferencesStore.capsaServer, cacheDir))
    private var aheadJob: Job? = null
    private var loadedAheadFrom: Pair<String?, Int>? = null
    private var pendingStart = PartStart.SAVED
    private var lastInitializedChapterId: String? = null

    /** Null while the reader is off screen: time in the background or with the phone locked is not reading time. */
    private var sessionStartMs: Long? = null
    private var initialProgressSnapshot: Float? = null
    private var maxProgressReached: Float = 0f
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
                recomputeDerivedState()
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
                recomputeDerivedState()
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
                applyPreferences(prefs)
            }
        }
    }

    private fun applyPreferences(prefs: ImageReaderPreferences) {
        val speed = if (prefs.webtoonAutoScrollSpeed <= 0f) {
            WebtoonReaderUiState.DEFAULT_AUTO_SCROLL_SPEED
        } else {
            prefs.webtoonAutoScrollSpeed.coerceIn(0.5f, 4.0f)
        }
        val sidePad = prefs.webtoonSidePaddingDp.coerceIn(0, 32)
        _uiState.update {
            it.copy(
                autoScrollSpeed = speed,
                sidePaddingDp = sidePad,
            )
        }
    }

    /** Shows the chapter at [index], once its file is open. Until then the current one stays on screen. */
    private suspend fun openActivePart(index: Int? = null, start: PartStart = PartStart.SAVED) = fileMutex.withLock {
        val sources = latestSources
        if (sources == null || !areChaptersLoaded) return@withLock
        val target = clampEpisodeIndex(index ?: _uiState.value.activeChapterIndex, latestChapters)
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
        recomputeDerivedState()
        previous?.close()
    }

    private fun recomputeDerivedState() {
        val current = _uiState.value
        val clampedIndex = clampEpisodeIndex(current.activeChapterIndex, latestChapters)
        val activeChapter = latestChapters.getOrNull(clampedIndex)
        val nextChapter = latestChapters.getOrNull(clampedIndex + 1)
        val pages = openFile.pagesOf(activeChapter, latestChapters)
        val realTiles = openFile.archive?.webtoonTiles.orEmpty().filter { it.pageIndex in pages }
        val stripCount = realTiles.size

        // The saved page can only be restored once the file is open and its length is known.
        val chapterChanged = stripCount > 0 && activeChapter?.id != lastInitializedChapterId
        val nextTarget = if (chapterChanged) {
            lastInitializedChapterId = activeChapter?.id
            val start = pendingStart
            pendingStart = PartStart.SAVED
            if (start == PartStart.SAVED) savedStripPlace(activeChapter, realTiles) else StripPlace()
        } else {
            current.targetStrip
        }

        _uiState.update { state ->
            state.copy(
                workTitle = latestWork?.title ?: "Untitled Webtoon",
                episodeTitle = activeChapter?.title ?: latestWork?.currentChapterLabel ?: "Episode 1",
                nextEpisodeTitle = nextChapter?.title,
                chapters = latestChapters,
                activeChapterIndex = clampedIndex,
                activeChapterId = activeChapter?.id,
                realTiles = realTiles,
                stripCount = stripCount,
                canCutFile = openFile.canCut(activeChapter),
                targetStrip = nextTarget,
                scrollSyncToken = if (chapterChanged) state.scrollSyncToken + 1 else state.scrollSyncToken,
            )
        }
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

    /** [syncToken] is the last restore request the list has carried out; until it is current, its strip is stale. */
    fun onProgressChanged(place: StripPlace, episodeProgress: Float, syncToken: Int) {
        if (_uiState.value.stripCount <= 0 || syncToken != _uiState.value.scrollSyncToken) return
        if (initialProgressSnapshot == null) {
            initialProgressSnapshot = episodeProgress
        }
        if (episodeProgress > maxProgressReached) {
            maxProgressReached = episodeProgress
        }

        val state = _uiState.value
        if (place.index > state.targetStrip.index) markStarted()
        _uiState.update { it.copy(targetStrip = place) }
        val page = state.realTiles.getOrNull(place.index)?.pageIndex
        if (page != null && state.activeChapterId to page != loadedAheadFrom) {
            loadedAheadFrom = state.activeChapterId to page
            loadAhead(page)
        }
        val stripCount = state.stripCount.coerceAtLeast(1)
        val currentStripNumber = (place.index + 1).coerceIn(1, stripCount)
        val reachedEnd = episodeProgress >= 0.96f || currentStripNumber >= stripCount
        val chapter = latestChapters.getOrNull(state.activeChapterIndex)
        val overallFraction = if (latestChapters.isNotEmpty()) {
            overallProgress(latestChapters, state.activeChapterIndex, episodeProgress)
                .coerceIn(0f, maxWorkProgress)
        } else {
            episodeProgress.coerceIn(0f, 1f)
        }
        val chapterLabel = chapter?.title ?: latestWork?.currentChapterLabel ?: "Episode 1"
        val shouldUpdateWork = overallFraction > highWaterProgress
        if (shouldUpdateWork) {
            highWaterProgress = overallFraction
        }
        viewModelScope.launch {
            // The last place is saved as the reader closes, which would cancel it halfway.
            withContext(NonCancellable) {
                if (chapter != null) {
                    repository.updateChapterProgress(
                        chapterId = chapter.id,
                        currentPage = currentStripNumber,
                        isRead = chapter.isRead || reachedEnd,
                        progressLocator = locatorOf(state, place),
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
    }

    private fun locatorOf(state: WebtoonReaderUiState, place: StripPlace): String? {
        val imageCount = state.archiveSource?.pages?.size ?: return null
        return place.toFilePosition(state.realTiles)?.let { buildStripLocator(it, imageCount) }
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

    fun onToggleAutoScroll() {
        _uiState.update { it.copy(autoScrollPlaying = !it.autoScrollPlaying) }
    }

    fun onPauseAutoScroll() {
        _uiState.update { it.copy(autoScrollPlaying = false) }
    }

    fun onAutoScrollSpeedChange(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 4.0f)
        viewModelScope.launch {
            repository.preferencesStore.updateImageReader {
                it.copy(webtoonAutoScrollSpeed = clamped)
            }
        }
    }

    fun onSidePaddingChange(padDp: Int) {
        val clamped = padDp.coerceIn(0, 32)
        viewModelScope.launch {
            repository.preferencesStore.updateImageReader {
                it.copy(webtoonSidePaddingDp = clamped)
            }
        }
    }

    fun onBrightnessDimChange(dim: Float) {
        _uiState.update { it.copy(brightnessDim = dim.coerceIn(0f, 0.75f)) }
    }

    fun onSelectChapter(index: Int) {
        if (index != _uiState.value.activeChapterIndex && index in latestChapters.indices) switchToEpisode(index)
    }

    fun onContinueNextEpisode(onNoNextChapter: () -> Unit) {
        val state = _uiState.value
        onPauseAutoScroll()
        val current = latestChapters.getOrNull(state.activeChapterIndex)
        if (current != null) {
            val count = state.stripCount.coerceAtLeast(1)
            viewModelScope.launch {
                repository.updateChapterProgress(
                    chapterId = current.id,
                    currentPage = count,
                    isRead = true,
                    progressLocator = locatorOf(state, StripPlace(count - 1, 1f)),
                )
            }
        }

        val nextIndex = state.activeChapterIndex + 1
        if (nextIndex in latestChapters.indices) {
            switchToEpisode(nextIndex)
        } else {
            onNoNextChapter()
        }
    }

    private fun switchToEpisode(index: Int) {
        onPauseAutoScroll()
        // One that was finished is being read again.
        val start = if (latestChapters[index].isRead) PartStart.BEGINNING else PartStart.SAVED
        viewModelScope.launch { openActivePart(index, start) }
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

    fun onStartPartHere(stripIndex: Int) {
        val tiles = _uiState.value.realTiles
        val page = tiles.getOrNull(stripIndex)?.pageIndex ?: return
        cutActivePart(page, positionsBefore = tiles.count { it.pageIndex < page })
    }

    fun onJoinWithPrevious(stripIndex: Int) {
        val state = _uiState.value
        val part = latestChapters.getOrNull(state.activeChapterIndex)?.takeIf(openFile::canCut) ?: return
        val previous = previousPartInFile(part, latestChapters) ?: return
        val previousPages = openFile.pagesOf(previous, latestChapters)
        val changed = joinToPrevious(
            previous = previous.copy(pageCount = previousPages.count()),
            part = part.copy(
                pageCount = openFile.pagesOf(part, latestChapters).count(),
                currentPage = stripIndex + 1,
            ),
            parts = latestChapters,
            positionsInPrevious = openFile.archive?.webtoonTiles.orEmpty().count { it.pageIndex in previousPages },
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
        if (_uiState.value.stripCount <= 0) return
        val endMs = System.currentTimeMillis()
        val durationSec = ((endMs - startMs) / 1000L).coerceAtLeast(1L)
        val initial = initialProgressSnapshot ?: 0f
        val progressDelta = ((maxProgressReached - initial) * 100f).coerceAtLeast(0f)
        initialProgressSnapshot = initialProgressSnapshot?.let { maxProgressReached }
        if (durationSec < 2L && progressDelta <= 0.5f) return

        val session = ReadingSession(
            workId = workId,
            mediaType = latestWork?.mediaType ?: MediaType.WEBTOON,
            startedAt = startMs,
            endedAt = endMs,
            durationSeconds = durationSec,
            pagesOrPercentDelta = progressDelta,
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
                return WebtoonReaderViewModel(
                    workId = workId,
                    initialChapterIndex = initialChapterIndex,
                    repository = repository,
                    cacheDir = cacheDir,
                ) as T
            }
        }
    }
}

private fun clampEpisodeIndex(activeIndex: Int, chapters: List<Chapter>): Int {
    return if (chapters.isNotEmpty() && activeIndex >= chapters.size) {
        chapters.lastIndex
    } else {
        activeIndex.coerceAtLeast(0)
    }
}
