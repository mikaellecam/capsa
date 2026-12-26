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
import app.capsa.core.model.computeResumeChapterIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

class MangaReaderViewModel(
    private val workId: String,
    initialChapterIndex: Int,
    private val repository: CapsaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        MangaReaderUiState(activeChapterIndex = initialChapterIndex.coerceAtLeast(0)),
    )
    val uiState: StateFlow<MangaReaderUiState> = _uiState.asStateFlow()

    private var autoResumeApplied = initialChapterIndex >= 0

    private var latestWork: Work? = null
    private var latestChapters: List<Chapter> = emptyList()
    private var loadedArchivePath: String? = null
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
    }

    private fun observeWorkAndChapters() {
        viewModelScope.launch {
            repository.observeWork(workId).collect { work ->
                latestWork = work
                if (work != null) {
                    highWaterProgress = maxOf(highWaterProgress, work.progressPercent)
                }
                recomputeDerivedState(syncPager = false)
            }
        }
        viewModelScope.launch {
            repository.observeChaptersForWork(workId).collect { chapters ->
                latestChapters = chapters
                if (!autoResumeApplied && chapters.isNotEmpty()) {
                    autoResumeApplied = true
                    val resumeIdx = computeResumeChapterIndex(chapters)
                    _uiState.update { it.copy(activeChapterIndex = resumeIdx) }
                }
                recomputeDerivedState(syncPager = false)
            }
        }
    }

    private fun observeSources() {
        viewModelScope.launch {
            repository.observeSourcesForWork(workId).collect { sources ->
                updateArchiveSource(sources)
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

    private suspend fun updateArchiveSource(sources: List<WorkSource>) {
        maxWorkProgress = if (sources.firstOrNull()?.sourceType == SourceType.WEB) MAX_WEB_SERIES_PROGRESS else 1f
        val localFile: File? = ComicArchivePageSource.resolveLocalCbzFile(sources)
        val path = localFile?.absolutePath
        if (path == loadedArchivePath) return
        loadedArchivePath = path

        val opened = if (localFile != null) {
            withContext(Dispatchers.IO) { ComicArchivePageSource.open(localFile) }
        } else {
            null
        }
        val previous = _uiState.value.archiveSource
        _uiState.update { it.copy(archiveSource = opened) }
        previous?.close()
        recomputeDerivedState(syncPager = true)
    }

    private fun recomputeDerivedState(syncPager: Boolean) {
        val current = _uiState.value
        val clampedChapterIndex = clampChapterIndex(current.activeChapterIndex, latestChapters)
        val activeChapter = latestChapters.getOrNull(clampedChapterIndex)
        val totalPages = resolveTotalPages(current.archiveSource)
        val spreads = buildMangaSpreads(totalPages, current.prefs.layoutMode)

        // The saved page can only be restored once the file is open and its length is known.
        val chapterChanged = totalPages > 0 && activeChapter?.id != lastInitializedChapterId
        val nextPageZeroBased = if (chapterChanged) {
            lastInitializedChapterId = activeChapter?.id
            val restored = resolveSavedPageZeroBased(activeChapter, totalPages)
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
        persistProgress(state, spread)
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
            ((state.activeChapterIndex.toFloat() + chapterFraction) / latestChapters.size.toFloat())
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
                    progressLocator = "page:$pageNumber/$totalPages",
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
        val current = _uiState.value
        if (index !in latestChapters.indices || index == current.activeChapterIndex) return
        selectChapterInternal(index)
    }

    fun onAdvanceChapterIfAvailable(): Boolean {
        val nextIndex = _uiState.value.activeChapterIndex + 1
        if (nextIndex !in latestChapters.indices) return false
        selectChapterInternal(nextIndex)
        return true
    }

    fun onPreviousChapterIfAvailable(): Boolean {
        val prevIndex = _uiState.value.activeChapterIndex - 1
        if (prevIndex !in latestChapters.indices) return false
        selectChapterInternal(prevIndex)
        return true
    }

    private fun selectChapterInternal(index: Int) {
        val targetChapter = latestChapters.getOrNull(index)
        lastInitializedChapterId = targetChapter?.id
        lastTrackedPage = 0
        _uiState.update {
            it.copy(
                activeChapterIndex = index,
                currentPageZeroBased = 0,
                zoomResetToken = it.zoomResetToken + 1,
                activeZoomScale = 1f,
            )
        }
        recomputeDerivedState(syncPager = true)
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
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MangaReaderViewModel(
                    workId = workId,
                    initialChapterIndex = initialChapterIndex,
                    repository = repository,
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

private fun resolveTotalPages(archiveSource: ComicArchivePageSource?): Int =
    (archiveSource?.pages?.size ?: 0).coerceAtLeast(0)

private fun resolveSavedPageZeroBased(activeChapter: Chapter?, totalPages: Int): Int {
    val saved = activeChapter?.currentPage ?: 1
    val maxIndex = (totalPages - 1).coerceAtLeast(0)
    return if (saved > 0) (saved - 1).coerceIn(0, maxIndex) else 0
}
