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

class WebtoonReaderViewModel(
    private val workId: String,
    initialChapterIndex: Int,
    private val repository: CapsaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        WebtoonReaderUiState(activeChapterIndex = initialChapterIndex.coerceAtLeast(0)),
    )
    val uiState: StateFlow<WebtoonReaderUiState> = _uiState.asStateFlow()

    private var autoResumeApplied = initialChapterIndex >= 0

    private var latestWork: Work? = null
    private var latestChapters: List<Chapter> = emptyList()
    private var loadedArchivePath: String? = null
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
    }

    private fun observeWorkAndChapters() {
        viewModelScope.launch {
            repository.observeWork(workId).collect { work ->
                latestWork = work
                if (work != null) {
                    highWaterProgress = maxOf(highWaterProgress, work.progressPercent)
                }
                recomputeDerivedState(forceScrollSync = false)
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
                recomputeDerivedState(forceScrollSync = false)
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
        _uiState.update {
            it.copy(
                archiveSource = opened,
                realTiles = opened?.webtoonTiles.orEmpty(),
            )
        }
        previous?.close()
        recomputeDerivedState(forceScrollSync = false)
    }

    private fun recomputeDerivedState(forceScrollSync: Boolean) {
        val current = _uiState.value
        val clampedIndex = clampEpisodeIndex(current.activeChapterIndex, latestChapters)
        val activeChapter = latestChapters.getOrNull(clampedIndex)
        val nextChapter = latestChapters.getOrNull(clampedIndex + 1)
        val realTiles = current.archiveSource?.webtoonTiles.orEmpty()
        val stripCount = resolveStripCount(realTiles.size)

        // The saved page can only be restored once the file is open and its length is known.
        val chapterChanged = stripCount > 0 && activeChapter?.id != lastInitializedChapterId
        val nextTargetStrip = if (chapterChanged) {
            lastInitializedChapterId = activeChapter?.id
            resolveSavedStripIndex(activeChapter, stripCount)
        } else {
            current.targetStripIndex.coerceIn(0, (stripCount - 1).coerceAtLeast(0))
        }
        val shouldSyncScroll = forceScrollSync || chapterChanged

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
                targetStripIndex = nextTargetStrip,
                scrollSyncToken = if (shouldSyncScroll) state.scrollSyncToken + 1 else state.scrollSyncToken,
            )
        }
    }

    private fun markStarted() {
        if (startedMarked) return
        startedMarked = true
        viewModelScope.launch { repository.markWorkStarted(workId) }
    }

    /** [syncToken] is the last restore request the list has carried out; until it is current, its strip is stale. */
    fun onProgressChanged(currentStripIndex: Int, episodeProgress: Float, syncToken: Int) {
        if (_uiState.value.stripCount <= 0 || syncToken != _uiState.value.scrollSyncToken) return
        if (initialProgressSnapshot == null) {
            initialProgressSnapshot = episodeProgress
        }
        if (episodeProgress > maxProgressReached) {
            maxProgressReached = episodeProgress
        }

        val state = _uiState.value
        if (currentStripIndex > state.targetStripIndex) markStarted()
        val stripCount = state.stripCount.coerceAtLeast(1)
        val currentStripNumber = (currentStripIndex + 1).coerceIn(1, stripCount)
        val reachedEnd = episodeProgress >= 0.96f || currentStripNumber >= stripCount
        val chapter = latestChapters.getOrNull(state.activeChapterIndex)
        val overallFraction = if (latestChapters.isNotEmpty()) {
            ((state.activeChapterIndex.toFloat() + episodeProgress) / latestChapters.size.toFloat())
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
            if (chapter != null) {
                repository.updateChapterProgress(
                    chapterId = chapter.id,
                    currentPage = currentStripNumber,
                    isRead = chapter.isRead || reachedEnd,
                    progressLocator = "strip:$currentStripNumber/$stripCount",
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
        val state = _uiState.value
        if (index !in latestChapters.indices || index == state.activeChapterIndex) return
        switchToEpisode(index)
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
                    progressLocator = "strip:$count/$count",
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
        lastInitializedChapterId = latestChapters.getOrNull(index)?.id
        _uiState.update {
            it.copy(
                activeChapterIndex = index,
                autoScrollPlaying = false,
                targetStripIndex = 0,
            )
        }
        recomputeDerivedState(forceScrollSync = true)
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
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return WebtoonReaderViewModel(
                    workId = workId,
                    initialChapterIndex = initialChapterIndex,
                    repository = repository,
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

private fun resolveStripCount(realTileCount: Int): Int = realTileCount.coerceAtLeast(0)

private fun resolveSavedStripIndex(activeChapter: Chapter?, stripCount: Int): Int {
    val saved = activeChapter?.currentPage ?: 0
    val maxIdx = (stripCount - 1).coerceAtLeast(0)
    return if (saved > 0) (saved - 1).coerceIn(0, maxIdx) else 0
}
