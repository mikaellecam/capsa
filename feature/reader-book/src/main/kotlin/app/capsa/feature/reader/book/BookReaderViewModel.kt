package app.capsa.feature.reader.book

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.fonts.CapsaFontManager
import app.capsa.core.model.Annotation
import app.capsa.core.model.BookReaderPreferences
import app.capsa.core.model.BookSearchHit
import app.capsa.core.model.Chapter
import app.capsa.core.model.MediaType
import app.capsa.core.model.Work
import app.capsa.core.model.buildPageLocator
import app.capsa.feature.reader.book.dictionary.BookReaderDictionaryController
import app.capsa.feature.reader.book.translation.BookReaderTranslationController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal class BookReaderViewModel(
    private val appContext: Context,
    private val workId: String,
    private val initialChapterIndex: Int,
    private val repository: CapsaRepository,
) : ViewModel() {

    private val preloadedSession = BookReaderPreloader.consumeSession(workId, initialChapterIndex)
    private var preloadedEngineKey: EngineInputKey? = preloadedSession?.toEngineInputKey()

    private val _uiState = MutableStateFlow(
        buildInitialUiState(preloadedSession, initialChapterIndex),
    )
    val uiState: StateFlow<BookReaderUiState> = _uiState.asStateFlow()

    private var initialResumeApplied = preloadedSession != null

    /** Null while the reader is off screen: time in the background or with the phone locked is not reading time. */
    private var sessionStartMs: Long? = null
    private val fontManager = CapsaFontManager.getInstance(appContext)

    val dictionary = BookReaderDictionaryController(
        appContext = appContext,
        workId = workId,
        repository = repository,
        scope = viewModelScope,
        latestAnnotationsProvider = { latestAnnotations },
        onFeedback = ::showFeedback,
        onStateChanged = { popover ->
            _uiState.update { state ->
                state.copy(
                    activeDefinition = popover,
                    activeInlineNote = if (popover != null) null else state.activeInlineNote,
                    hudVisible = if (popover != null) false else state.hudVisible,
                )
            }
        },
    )

    val annotations = BookReaderAnnotationController(
        workId = workId,
        repository = repository,
        scope = viewModelScope,
        currentStateProvider = { _uiState.value },
        chaptersProvider = { latestDbChapters },
        annotationsProvider = { latestAnnotations },
        updateCachedAnnotations = { latestAnnotations = it },
        onSkipNextHtmlRebuild = { skipNextHighlightHtmlRebuild = true },
        onInlineNoteUpdated = { updated ->
            _uiState.update { state ->
                val current = state.activeInlineNote
                state.copy(
                    activeInlineNote = if (current?.annotation?.id == updated.id) {
                        current.copy(annotation = updated)
                    } else {
                        current
                    },
                )
            }
        },
        onInlineNoteCleared = { _uiState.update { it.copy(activeInlineNote = null) } },
        onFeedback = ::showFeedback,
    )

    val translation = BookReaderTranslationController(
        appContext = appContext,
        scope = viewModelScope,
        preferencesProvider = { latestPrefs },
        updatePreferences = ::updatePreferences,
        bookLanguageProvider = { (_uiState.value.activeContent as? ActiveBookContent.Epub)?.engine?.language },
        dictionary = dictionary,
        onStateChanged = { popover ->
            _uiState.update { state ->
                state.copy(
                    activeTranslation = popover,
                    activeInlineNote = if (popover != null) null else state.activeInlineNote,
                    hudVisible = if (popover != null) false else state.hudVisible,
                )
            }
        },
    )

    private val search = BookReaderSearchController(
        scope = viewModelScope,
        uiState = _uiState,
        onDismissOverlays = { dismissPopovers() },
        onNavigateToChapter = { chapterIndex -> openUnit(index = chapterIndex, atEnd = false) },
    )

    private var startedMarked = false
    private var initialProgressCaptured = preloadedSession != null
    private var initialProgressFraction = preloadedSession?.work?.progressPercent ?: 0f
    private var highWaterProgress = initialProgressFraction
    private var latestWork: Work? = preloadedSession?.work
    private var latestDbChapters: List<Chapter> = preloadedSession?.dbChapters.orEmpty()
    private var latestAnnotations: List<Annotation> = preloadedSession?.annotations.orEmpty()
    private var latestPrefs: BookReaderPreferences = preloadedSession?.preferences ?: BookReaderPreferences()
    private var latestRawHtml: String? = preloadedSession?.rawHtml
    private var latestPrevChapter: NeighborChapterPreview? = preloadedSession?.prevChapter
    private var latestNextChapter: NeighborChapterPreview? = preloadedSession?.nextChapter
    private var latestHighlights: List<ChapterHighlightDecoration> = preloadedSession?.highlights.orEmpty()
    private var skipNextHighlightHtmlRebuild = false
    private var openChapterAtEnd = false
    private var openChapterInitialFraction = 0f
    private var openChapterInitialPageOffset = preloadedSession?.resume?.pageOffset ?: 0
    private var openChapterInitialPosition: Double? = preloadedSession?.resume?.position
    private var inChapterScrollFraction = 0f

    private var chapterLoadJob: Job? = null
    private var feedbackJob: Job? = null

    init {
        if (preloadedSession != null) {
            scheduleDeferredChapterMetadataSync(preloadedSession.engine, preloadedSession.dbChapters)
        }
        startObservers()
    }

    fun toggleHud() {
        dismissPopovers()
        search.cancelPending()
        _uiState.update {
            val nextHud = !it.hudVisible
            it.copy(
                hudVisible = nextHud,
                activeInlineNote = null,
                isSearchExpanded = if (!nextHud) false else it.isSearchExpanded,
                searchQuery = if (!nextHud) "" else it.searchQuery,
                searchHits = if (!nextHud) emptyList() else it.searchHits,
                isSearching = if (!nextHud) false else it.isSearching,
            )
        }
    }

    fun openInlineSearch(initialQuery: String = "") = search.open(initialQuery)

    fun closeInlineSearch() = search.close()

    fun updateSearchQuery(query: String) = search.updateQuery(query)

    fun selectSearchResult(chapterIndex: Int) = search.selectResult(chapterIndex)

    fun setActiveSheet(mode: ReaderSheetMode) {
        dismissPopovers()
        if (mode != ReaderSheetMode.NONE) {
            closeInlineSearch()
        }
        _uiState.update {
            it.copy(
                activeSheet = mode,
                activeInlineNote = null,
            )
        }
    }

    fun onSelectionChanged(selection: ReaderTextSelection?) {
        if (selection == null) {
            dismissPopovers()
        }
        _uiState.update { state ->
            state.copy(
                activeSelection = selection,
                activeInlineNote = if (selection != null) null else state.activeInlineNote,
                hudVisible = if (selection != null) false else state.hudVisible,
            )
        }
    }

    fun onTapInlineNote(
        annotationId: String,
        topRatio: Float,
        bottomRatio: Float,
        centerXRatio: Float,
    ) {
        val match = latestAnnotations.firstOrNull {
            it.id == annotationId && !it.noteText.isNullOrBlank()
        } ?: return
        dismissPopovers()
        _uiState.update {
            it.copy(
                activeInlineNote = ActiveInlineNote(
                    annotation = match,
                    topRatio = topRatio.coerceIn(0f, 1f),
                    bottomRatio = bottomRatio.coerceIn(0f, 1f),
                    centerXRatio = centerXRatio.coerceIn(0f, 1f),
                ),
                activeSelection = null,
                hudVisible = false,
            )
        }
    }

    fun dismissInlineNote() {
        _uiState.update { it.copy(activeInlineNote = null) }
    }

    /** Defines a word that has no selection on the page, such as a dictionary link inside the book. */
    fun lookupWord(word: String) {
        dismissPopovers()
        dictionary.define(ReaderTextSelection(text = word, topRatio = 0.4f, bottomRatio = 0.4f))
    }

    private fun dismissPopovers() {
        translation.dismiss()
        dictionary.dismiss()
    }

    /** A PDF is stored as one chapter covering all its pages. */
    private fun storedChapterAt(index: Int, content: ActiveBookContent): Chapter? =
        latestDbChapters.getOrNull(if (content is ActiveBookContent.Pdf) 0 else index)

    fun onPaginationChanged(pageIndex: Int, totalPages: Int, positionInChapter: Double) {
        // The previous chapter stays on screen while the next one loads; its pages must not count for the new one.
        if (chapterLoadJob?.isActive == true) return
        val safeTotal = totalPages.coerceAtLeast(1)
        val safePage = pageIndex.coerceIn(0, safeTotal - 1)
        inChapterScrollFraction = if (safeTotal <= 1) {
            1f
        } else {
            (safePage.toFloat() / (safeTotal - 1).toFloat()).coerceIn(0f, 1f)
        }
        val before = _uiState.value
        val pageChanged = safePage != before.currentVirtualPage
        // A new page count means the text was laid out again, which moves the page without the reader turning it.
        if (pageChanged && safeTotal == before.totalVirtualPages && before.hasReadableContent) markStarted()
        if (pageChanged) {
            dismissPopovers()
        }
        _uiState.update { state ->
            state.copy(
                currentVirtualPage = safePage,
                totalVirtualPages = safeTotal,
                positionInChapter = positionInChapter,
                activeInlineNote = if (pageChanged) null else state.activeInlineNote,
                overallProgressFraction = computeOverallProgress(
                    safeIndex = state.currentIndex,
                    totalUnits = state.totalUnits,
                    inChapterFraction = inChapterScrollFraction,
                    content = state.activeContent,
                ),
            )
        }
        val state = _uiState.value
        if (state.hasReadableContent && latestWork != null) {
            val prevHighWater = highWaterProgress
            highWaterProgress = maxOf(highWaterProgress, state.overallProgressFraction)
            viewModelScope.launch {
                val updated = BookReaderPersistence.saveLightweightProgress(
                    repository = repository,
                    workId = workId,
                    chapter = latestDbChapters.getOrNull(state.currentIndex),
                    locator = state.currentLocator(),
                    virtualPageIndex = safePage,
                    totalVirtualPages = safeTotal,
                    progress = state.overallProgressFraction,
                    currentWorkProgress = prevHighWater,
                    unitLabel = state.unitLabel,
                )
                if (updated != null) updateCachedChapter(updated)
            }
        }
    }

    private fun markStarted() {
        if (startedMarked) return
        startedMarked = true
        viewModelScope.launch { repository.markWorkStarted(workId) }
    }

    fun changeChapter(chapterDelta: Int, pageOffset: Int = 0): Boolean {
        if (chapterDelta == 0) return false
        val state = _uiState.value
        val targetIndex = (state.currentIndex + chapterDelta)
            .coerceIn(0, (state.totalUnits - 1).coerceAtLeast(0))
        if (targetIndex == state.currentIndex) {
            if (chapterDelta > 0) showFeedback("End of book")
            return false
        }
        openUnit(
            index = targetIndex,
            atEnd = chapterDelta < 0,
            initialPageOffset = pageOffset.coerceAtLeast(0),
        )
        return true
    }

    fun selectUnit(index: Int) {
        openUnit(index = index, atEnd = false)
        _uiState.update { it.copy(activeSheet = ReaderSheetMode.NONE) }
    }

    fun seekToBookPosition(chapterIndex: Int, pageFraction: Float) {
        openUnit(
            index = chapterIndex,
            atEnd = false,
            initialFraction = pageFraction.coerceIn(0f, 1f),
        )
    }

    fun jumpToAnnotation(annotation: Annotation) {
        extractChapterFromLocator(annotation.locatorJson)?.let { chapterNumber ->
            openUnit(index = chapterNumber - 1, atEnd = false)
        }
        _uiState.update { it.copy(activeSheet = ReaderSheetMode.NONE) }
    }

    fun updatePreferences(transform: (BookReaderPreferences) -> BookReaderPreferences) {
        val updated = transform(latestPrefs)
        latestPrefs = updated
        _uiState.update { it.copy(readerPrefs = updated) }
        viewModelScope.launch { repository.preferencesStore.updateBookReader { updated } }
    }

    suspend fun searchInBook(query: String): List<BookSearchHit> = search.searchInBook(query)

    fun showFeedback(message: String) {
        feedbackJob?.cancel()
        _uiState.update { it.copy(statusFeedback = message) }
        feedbackJob = viewModelScope.launch {
            delay(FEEDBACK_DURATION_MS)
            _uiState.update { it.copy(statusFeedback = null) }
        }
    }

    /** Starts a reading session when the reader comes on screen, and saves it as soon as the reader leaves it. */
    fun onScreenVisibilityChanged(isVisible: Boolean) {
        val state = _uiState.value
        val startMs = sessionStartMs
        sessionStartMs = if (isVisible) System.currentTimeMillis() else null
        if (isVisible && state.hasReadableContent) initialProgressFraction = state.overallProgressFraction
        if (isVisible || startMs == null || !state.hasReadableContent) return
        BookReaderPersistence.persistSessionAsync(
            repository = repository,
            workId = workId,
            sessionStartMs = startMs,
            initialProgressFraction = initialProgressFraction,
            currentWorkProgress = highWaterProgress,
            mediaType = latestWork?.mediaType ?: MediaType.BOOK,
            matchingChapter = storedChapterAt(state.currentIndex, state.activeContent),
            state = state,
        )
    }

    override fun onCleared() {
        onScreenVisibilityChanged(isVisible = false)
        closeActiveBookContent(_uiState.value.activeContent)
        dictionary.close()
        super.onCleared()
    }

    private fun startObservers() {
        viewModelScope.launch {
            repository.bookReaderPreferences.collect { prefs ->
                latestPrefs = prefs
                _uiState.update { it.copy(readerPrefs = prefs) }
            }
        }
        viewModelScope.launch {
            repository.observeChaptersForWork(workId).collect { chapters ->
                latestDbChapters = chapters
                val pageCounts = chapters.mapIndexed { idx, ch ->
                    idx to ch.pageCount.coerceAtLeast(1)
                }.toMap()
                _uiState.update { it.copy(chapterPageCounts = pageCounts) }
            }
        }
        observeAnnotations()
        observeEngineInputs()
    }

    private fun observeAnnotations() {
        viewModelScope.launch {
            repository.observeAnnotationsForWork(workId).collect { annotations ->
                latestAnnotations = annotations
                val state = _uiState.value
                val isBookmarked = findCurrentBookmark(annotations, state.currentIndex) != null
                val newHighlights = computeChapterHighlights(
                    annotations = annotations,
                    safeIndex = state.currentIndex,
                    dbChapters = latestDbChapters,
                )
                val updatedHtml = rebuildHtmlIfHighlightsChanged(state, newHighlights)
                val syncedInlineNote = state.activeInlineNote?.let { active ->
                    annotations.firstOrNull { it.id == active.annotation.id && !it.noteText.isNullOrBlank() }
                        ?.let { active.copy(annotation = it) }
                }
                _uiState.update {
                    it.copy(
                        annotations = annotations,
                        isBookmarked = isBookmarked,
                        activeInlineNote = syncedInlineNote,
                        styledHtml = updatedHtml ?: it.styledHtml,
                    )
                }
            }
        }
    }

    private fun rebuildHtmlIfHighlightsChanged(
        state: BookReaderUiState,
        newHighlights: List<ChapterHighlightDecoration>,
    ): String? {
        val rawHtml = latestRawHtml ?: return null
        if (newHighlights == latestHighlights) return null
        latestHighlights = newHighlights
        if (skipNextHighlightHtmlRebuild) {
            skipNextHighlightHtmlRebuild = false
            return null
        }
        val installedFont = fontManager.findInstalledFont(latestPrefs.fontFamily)
        return buildStyledReaderHtml(
            chapterTitle = state.unitLabel,
            chapterBodyHtml = rawHtml,
            preferences = latestPrefs,
            highlights = newHighlights,
            startAtEnd = false,
            initialPosition = state.positionInChapter,
            installedFont = installedFont,
            customFontFaceCss = fontManager.buildReaderFontFaceCss(latestPrefs.fontFamily),
            prevChapter = latestPrevChapter,
            nextChapter = latestNextChapter,
            initialHudOverview = state.hudVisible,
        )
    }

    private fun observeEngineInputs() {
        viewModelScope.launch {
            combine(
                repository.observeWork(workId),
                repository.observeSourcesForWork(workId),
                repository.observeChaptersForWork(workId),
            ) { work, sources, dbChapters ->
                EngineInput(work, dbChapters, selectPrimaryBookSource(sources))
            }.distinctUntilChangedBy { input -> input.toEngineInputKey() }.collect { input ->
                val currentKey = input.toEngineInputKey()
                if (preloadedEngineKey != null && currentKey == preloadedEngineKey) {
                    preloadedEngineKey = null
                    latestWork = input.work
                    latestDbChapters = input.dbChapters
                } else {
                    preloadedEngineKey = null
                    handleEngineInput(input)
                }
            }
        }
    }

    private suspend fun handleEngineInput(input: EngineInput) {
        latestWork = input.work
        latestDbChapters = input.dbChapters
        if (!initialProgressCaptured && input.work != null) {
            initialProgressFraction = input.work.progressPercent
            highWaterProgress = maxOf(highWaterProgress, input.work.progressPercent)
            initialProgressCaptured = true
        }

        val previousContent = _uiState.value.activeContent
        val resolved = resolveActiveBookContent(appContext, input)
        if (!currentCoroutineContext().isActive) {
            // The reader was closed while the book was opening, so onCleared never saw it.
            closeActiveBookContent(resolved)
            return
        }
        val totalUnits = resolveTotalUnits(resolved, input.dbChapters)
        val (safeIndex, savedPageOffset, savedPosition) = if (!initialResumeApplied) {
            initialResumeApplied = true
            resolveInitialBookResume(
                requestedChapterIndex = initialChapterIndex,
                dbChapters = input.dbChapters,
                work = input.work,
                totalUnits = totalUnits,
                isPdf = resolved is ActiveBookContent.Pdf,
            )
        } else {
            BookResume(
                chapterIndex = _uiState.value.currentIndex.coerceIn(0, (totalUnits - 1).coerceAtLeast(0)),
                position = _uiState.value.positionInChapter,
            )
        }
        val unitLabel = resolveUnitLabel(resolved, safeIndex, totalUnits)
        val savedChapterPages = (input.dbChapters.getOrNull(safeIndex)?.pageCount ?: 1).coerceAtLeast(1)
        val clampedPageOffset = savedPageOffset.coerceIn(0, (savedChapterPages - 1).coerceAtLeast(0))
        openChapterAtEnd = false
        openChapterInitialFraction = 0f
        openChapterInitialPageOffset = clampedPageOffset
        openChapterInitialPosition = savedPosition
        inChapterScrollFraction = if (savedChapterPages <= 1) {
            0f
        } else {
            (clampedPageOffset.toFloat() / (savedChapterPages - 1).toFloat()).coerceIn(0f, 1f)
        }
        _uiState.update { state ->
            state.withResolvedBookContent(
                resolved = resolved,
                work = input.work,
                unitLabel = unitLabel,
                resume = BookResume(safeIndex, clampedPageOffset, savedPosition),
                totalUnits = totalUnits,
                savedChapterPages = savedChapterPages,
                inChapterScrollFraction = inChapterScrollFraction,
                annotations = latestAnnotations,
            )
        }
        closeActiveBookContent(previousContent)
        onUnitActivated(resolved, safeIndex, totalUnits, unitLabel)
        if (resolved is ActiveBookContent.Epub && resolved.engine is LocalEpubReaderEngine) {
            scheduleDeferredChapterMetadataSync(resolved.engine, input.dbChapters)
        }
    }

    private fun scheduleDeferredChapterMetadataSync(
        engine: LocalEpubReaderEngine,
        dbChapters: List<Chapter>,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            delay(CHAPTER_METADATA_SYNC_DELAY_MS)
            BookReaderPersistence.syncEpubChaptersMetadata(
                repository = repository,
                engine = engine,
                dbChapters = dbChapters,
            )
        }
    }

    private fun openUnit(
        index: Int,
        atEnd: Boolean,
        initialFraction: Float = 0f,
        initialPageOffset: Int = 0,
    ) {
        val state = _uiState.value
        val safeIndex = index.coerceIn(0, (state.totalUnits - 1).coerceAtLeast(0))
        val safeOffset = initialPageOffset.coerceAtLeast(0)
        if (safeIndex != state.currentIndex && state.hasReadableContent) markStarted()
        openChapterAtEnd = atEnd
        openChapterInitialFraction = if (atEnd) 1f else initialFraction.coerceIn(0f, 1f)
        openChapterInitialPageOffset = safeOffset
        openChapterInitialPosition = null
        val knownPages = (state.chapterPageCounts[safeIndex] ?: 1).coerceAtLeast(1)
        val expectedPage = when {
            atEnd -> (knownPages - 1 - safeOffset).coerceIn(0, knownPages - 1)
            safeOffset > 0 -> safeOffset.coerceIn(0, knownPages - 1)
            else -> (openChapterInitialFraction * (knownPages - 1)).roundToInt().coerceIn(0, knownPages - 1)
        }
        inChapterScrollFraction = if (knownPages <= 1) {
            if (atEnd) 1f else 0f
        } else {
            (expectedPage.toFloat() / (knownPages - 1).toFloat()).coerceIn(0f, 1f)
        }
        val unitLabel = resolveUnitLabel(state.activeContent, safeIndex, state.totalUnits)
        val progress = computeOverallProgress(
            safeIndex = safeIndex,
            totalUnits = state.totalUnits,
            inChapterFraction = inChapterScrollFraction,
            content = state.activeContent,
        )

        dismissPopovers()
        _uiState.update {
            it.copy(
                currentIndex = safeIndex,
                unitLabel = unitLabel,
                currentVirtualPage = expectedPage,
                totalVirtualPages = knownPages,
                positionInChapter = null,
                activeSelection = null,
                activeInlineNote = null,
                overallProgressFraction = progress,
                isBookmarked = findCurrentBookmark(latestAnnotations, safeIndex) != null,
            )
        }
        onUnitActivated(state.activeContent, safeIndex, state.totalUnits, unitLabel)
    }

    private fun onUnitActivated(
        content: ActiveBookContent,
        safeIndex: Int,
        totalUnits: Int,
        unitLabel: String,
    ) {
        if (content.isReadable && latestWork != null) {
            val progress = computeOverallProgress(safeIndex, totalUnits, 0f, content)
            val prevHighWater = highWaterProgress
            highWaterProgress = maxOf(highWaterProgress, progress)
            viewModelScope.launch {
                if (content is ActiveBookContent.Pdf) {
                    val updated = BookReaderPersistence.saveLightweightProgress(
                        repository = repository,
                        workId = workId,
                        chapter = storedChapterAt(safeIndex, content),
                        locator = buildPageLocator(safeIndex, totalUnits.coerceAtLeast(1)),
                        virtualPageIndex = safeIndex,
                        totalVirtualPages = totalUnits.coerceAtLeast(1),
                        progress = progress,
                        currentWorkProgress = prevHighWater,
                        unitLabel = unitLabel,
                    )
                    if (updated != null) updateCachedChapter(updated)
                } else if (progress > prevHighWater) {
                    repository.updateWorkProgress(workId, progress, unitLabel)
                }
            }
        }
        if (content !is ActiveBookContent.Epub) return

        chapterLoadJob?.cancel()
        latestRawHtml = null
        latestPrevChapter = null
        latestNextChapter = null
        chapterLoadJob = viewModelScope.launch {
            val bundle = loadStyledChapterBundle(
                ChapterLoadRequest(
                    engine = content.engine,
                    safeIndex = safeIndex,
                    totalUnits = totalUnits,
                    unitLabel = unitLabel,
                    preferences = latestPrefs,
                    annotations = latestAnnotations,
                    dbChapters = latestDbChapters,
                    fontManager = fontManager,
                    startAtEnd = openChapterAtEnd,
                    initialPageFraction = openChapterInitialFraction,
                    initialPageOffset = openChapterInitialPageOffset,
                    initialPosition = openChapterInitialPosition,
                    initialHudOverview = _uiState.value.hudVisible,
                ),
            )
            latestRawHtml = bundle.rawHtml
            latestPrevChapter = bundle.prevChapter
            latestNextChapter = bundle.nextChapter
            latestHighlights = bundle.highlights
            skipNextHighlightHtmlRebuild = false
            _uiState.update { it.copy(styledHtml = bundle.styledHtml) }
        }
    }

    private fun updateCachedChapter(updated: Chapter) {
        latestDbChapters = latestDbChapters.map { existing ->
            if (existing.id == updated.id) updated else existing
        }
    }

    companion object {
        private const val FEEDBACK_DURATION_MS = 2200L
        private const val CHAPTER_METADATA_SYNC_DELAY_MS = 400L

        fun provideFactory(
            appContext: Context,
            workId: String,
            initialChapterIndex: Int,
            repository: CapsaRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                BookReaderViewModel(
                    appContext = appContext,
                    workId = workId,
                    initialChapterIndex = initialChapterIndex,
                    repository = repository,
                ) as T
        }
    }
}
