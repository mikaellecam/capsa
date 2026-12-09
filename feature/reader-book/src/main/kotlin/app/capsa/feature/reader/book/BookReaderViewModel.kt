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
import app.capsa.feature.reader.book.dictionary.BookReaderDictionaryController
import app.capsa.feature.reader.book.translation.BookReaderTranslationController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

internal class BookReaderViewModel(
    private val appContext: Context,
    private val workId: String,
    private val initialChapterIndex: Int,
    private val repository: CapsaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        BookReaderUiState(currentIndex = initialChapterIndex.coerceAtLeast(0)),
    )
    val uiState: StateFlow<BookReaderUiState> = _uiState.asStateFlow()

    private var initialResumeApplied = false

    private val sessionStartMs = System.currentTimeMillis()
    private val sessionRecorded = AtomicBoolean(false)
    private val fontManager = CapsaFontManager.getInstance(appContext)

    val dictionary = BookReaderDictionaryController(
        appContext = appContext,
        workId = workId,
        repository = repository,
        scope = viewModelScope,
        latestAnnotationsProvider = { latestAnnotations },
        onFeedback = ::showFeedback,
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
        offlineDictionaryLookup = dictionary::lookup,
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

    private var initialProgressCaptured = false
    private var initialProgressFraction = 0f
    private var latestWork: Work? = null
    private var latestDbChapters: List<Chapter> = emptyList()
    private var latestAnnotations: List<Annotation> = emptyList()
    private var latestPrefs: BookReaderPreferences = BookReaderPreferences()
    private var latestRawHtml: String? = null
    private var latestPrevChapter: NeighborChapterPreview? = null
    private var latestNextChapter: NeighborChapterPreview? = null
    private var latestHighlights: List<ChapterHighlightDecoration> = emptyList()
    private var skipNextHighlightHtmlRebuild = false
    private var openChapterAtEnd = false
    private var openChapterInitialFraction = 0f
    private var openChapterInitialPageOffset = 0
    private var inChapterScrollFraction = 0f

    private var chapterLoadJob: Job? = null
    private var feedbackJob: Job? = null

    init {
        startObservers()
    }

    fun toggleHud() {
        translation.dismiss()
        _uiState.update { it.copy(hudVisible = !it.hudVisible, activeInlineNote = null) }
    }

    fun setActiveSheet(mode: ReaderSheetMode, initialTocSearch: String = "") {
        translation.dismiss()
        _uiState.update {
            it.copy(
                activeSheet = mode,
                activeInlineNote = null,
                tocInitialSearchQuery = if (mode == ReaderSheetMode.SEARCH) initialTocSearch else "",
            )
        }
    }

    fun onSelectionChanged(selection: ReaderTextSelection?) {
        if (selection == null) {
            translation.dismiss()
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
        translation.dismiss()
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

    fun lookupWord(word: String) {
        translation.dismiss()
        _uiState.update {
            it.copy(
                dictionaryQuery = word,
                activeSelection = null,
                activeInlineNote = null,
                activeSheet = ReaderSheetMode.DICTIONARY,
            )
        }
    }

    fun onPaginationChanged(pageIndex: Int, totalPages: Int) {
        val safeTotal = totalPages.coerceAtLeast(1)
        val safePage = pageIndex.coerceIn(0, safeTotal - 1)
        inChapterScrollFraction = if (safeTotal <= 1) {
            1f
        } else {
            (safePage.toFloat() / (safeTotal - 1).toFloat()).coerceIn(0f, 1f)
        }
        val pageChanged = safePage != _uiState.value.currentVirtualPage
        if (pageChanged) {
            translation.dismiss()
        }
        _uiState.update { state ->
            state.copy(
                currentVirtualPage = safePage,
                totalVirtualPages = safeTotal,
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
        if (state.activeContent !is ActiveBookContent.Loading && latestWork != null) {
            viewModelScope.launch {
                BookReaderPersistence.saveLightweightProgress(
                    repository = repository,
                    workId = workId,
                    chapter = latestDbChapters.getOrNull(state.currentIndex),
                    safeIndex = state.currentIndex,
                    virtualPageIndex = safePage,
                    totalVirtualPages = safeTotal,
                    progress = state.overallProgressFraction,
                    unitLabel = state.unitLabel,
                )
            }
        }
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
        viewModelScope.launch { repository.preferencesStore.updateBookReader(transform) }
    }

    suspend fun searchInBook(query: String): List<BookSearchHit> {
        val engine = (_uiState.value.activeContent as? ActiveBookContent.Epub)?.engine
        return engine?.search(query).orEmpty()
    }

    fun showFeedback(message: String) {
        feedbackJob?.cancel()
        _uiState.update { it.copy(statusFeedback = message) }
        feedbackJob = viewModelScope.launch {
            delay(FEEDBACK_DURATION_MS)
            _uiState.update { it.copy(statusFeedback = null) }
        }
    }

    fun persistSessionAndProgress() {
        if (!sessionRecorded.compareAndSet(false, true)) return
        val state = _uiState.value
        BookReaderPersistence.persistSessionAsync(
            repository = repository,
            workId = workId,
            sessionStartMs = sessionStartMs,
            initialProgressFraction = initialProgressFraction,
            mediaType = latestWork?.mediaType ?: MediaType.BOOK,
            matchingChapter = latestDbChapters.getOrNull(state.currentIndex),
            state = state,
        )
    }

    override fun onCleared() {
        persistSessionAndProgress()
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
        viewModelScope.launch {
            dictionary.installedPacks.collect { packs ->
                _uiState.update { it.copy(installedDictionaries = packs) }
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
                        bookGlossary = extractBookGlossaryEntries(annotations),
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
            }.distinctUntilChangedBy { input ->
                EngineInputKey(
                    workId = input.work?.id,
                    title = input.work?.title,
                    chapterCount = input.dbChapters.size,
                    sourceId = input.primarySource?.id,
                    localCachePath = input.primarySource?.localCachePath,
                    uriOrRemoteId = input.primarySource?.uriOrRemoteId,
                )
            }.collect { input ->
                handleEngineInput(input)
            }
        }
    }

    private suspend fun handleEngineInput(input: EngineInput) {
        latestWork = input.work
        latestDbChapters = input.dbChapters
        if (!initialProgressCaptured && input.work != null) {
            initialProgressFraction = input.work.progressPercent
            initialProgressCaptured = true
        }

        val previousContent = _uiState.value.activeContent
        val resolved = resolveActiveBookContent(appContext, input)
        val totalUnits = resolveTotalUnits(resolved, input.dbChapters)
        val (safeIndex, savedPageOffset) = if (!initialResumeApplied) {
            initialResumeApplied = true
            resolveInitialBookResume(
                requestedChapterIndex = initialChapterIndex,
                dbChapters = input.dbChapters,
                work = input.work,
                totalUnits = totalUnits,
                isPdf = resolved is ActiveBookContent.Pdf,
            )
        } else {
            _uiState.value.currentIndex.coerceIn(0, (totalUnits - 1).coerceAtLeast(0)) to 0
        }
        val unitLabel = resolveUnitLabel(resolved, safeIndex, totalUnits)
        val savedChapterPages = (input.dbChapters.getOrNull(safeIndex)?.pageCount ?: 1).coerceAtLeast(1)
        val clampedPageOffset = savedPageOffset.coerceIn(0, (savedChapterPages - 1).coerceAtLeast(0))
        openChapterAtEnd = false
        openChapterInitialFraction = 0f
        openChapterInitialPageOffset = clampedPageOffset
        inChapterScrollFraction = if (savedChapterPages <= 1) {
            0f
        } else {
            (clampedPageOffset.toFloat() / (savedChapterPages - 1).toFloat()).coerceIn(0f, 1f)
        }
        _uiState.update { state ->
            state.copy(
                activeContent = resolved,
                bookTitle = resolveBookTitle(resolved, input.work),
                unitLabel = unitLabel,
                currentIndex = safeIndex,
                totalUnits = totalUnits,
                currentVirtualPage = clampedPageOffset,
                totalVirtualPages = savedChapterPages,
                overallProgressFraction = computeOverallProgress(
                    safeIndex = safeIndex,
                    totalUnits = totalUnits,
                    inChapterFraction = inChapterScrollFraction,
                    content = resolved,
                ),
                styledHtml = null,
                hudVisible = if (resolved is ActiveBookContent.Unavailable) true else state.hudVisible,
                isBookmarked = findCurrentBookmark(latestAnnotations, safeIndex) != null,
                tocEntries = buildTocEntries(resolved),
                canSearchInBook = resolved is ActiveBookContent.Epub,
            )
        }
        closeActiveBookContent(previousContent)
        onUnitActivated(resolved, safeIndex, totalUnits, unitLabel)
        if (resolved is ActiveBookContent.Epub && resolved.engine is LocalEpubReaderEngine) {
            viewModelScope.launch(Dispatchers.IO) {
                delay(CHAPTER_METADATA_SYNC_DELAY_MS)
                BookReaderPersistence.syncEpubChaptersMetadata(
                    repository = repository,
                    engine = resolved.engine,
                    dbChapters = input.dbChapters,
                )
            }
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
        openChapterAtEnd = atEnd
        openChapterInitialFraction = if (atEnd) 1f else initialFraction.coerceIn(0f, 1f)
        openChapterInitialPageOffset = safeOffset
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

        translation.dismiss()
        _uiState.update {
            it.copy(
                currentIndex = safeIndex,
                unitLabel = unitLabel,
                currentVirtualPage = expectedPage,
                totalVirtualPages = knownPages,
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
        if (content !is ActiveBookContent.Loading && latestWork != null) {
            val progress = computeOverallProgress(safeIndex, totalUnits, 0f, content)
            viewModelScope.launch {
                if (content is ActiveBookContent.Pdf) {
                    BookReaderPersistence.saveLightweightProgress(
                        repository = repository,
                        workId = workId,
                        chapter = latestDbChapters.getOrNull(safeIndex),
                        safeIndex = safeIndex,
                        virtualPageIndex = 0,
                        totalVirtualPages = totalUnits.coerceAtLeast(1),
                        progress = progress,
                        unitLabel = unitLabel,
                    )
                } else {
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
            val (rawHtml, prevChapter, nextChapter) = coroutineScope {
                val mainDeferred = async(Dispatchers.IO) {
                    content.engine.loadChapterHtml(safeIndex)
                }
                val prevDeferred = if (safeIndex > 0) {
                    async(Dispatchers.IO) {
                        runCatching {
                            NeighborChapterPreview(
                                title = resolveUnitLabel(content, safeIndex - 1, totalUnits),
                                bodyHtml = content.engine.loadChapterHtml(safeIndex - 1),
                                highlights = computeChapterHighlights(
                                    latestAnnotations,
                                    safeIndex - 1,
                                    latestDbChapters,
                                ),
                            )
                        }.getOrNull()
                    }
                } else {
                    null
                }
                val nextDeferred = if (safeIndex < totalUnits - 1) {
                    async(Dispatchers.IO) {
                        runCatching {
                            NeighborChapterPreview(
                                title = resolveUnitLabel(content, safeIndex + 1, totalUnits),
                                bodyHtml = content.engine.loadChapterHtml(safeIndex + 1),
                                highlights = computeChapterHighlights(
                                    latestAnnotations,
                                    safeIndex + 1,
                                    latestDbChapters,
                                ),
                            )
                        }.getOrNull()
                    }
                } else {
                    null
                }
                Triple(mainDeferred.await(), prevDeferred?.await(), nextDeferred?.await())
            }
            val highlights = computeChapterHighlights(latestAnnotations, safeIndex, latestDbChapters)
            val installedFont = fontManager.findInstalledFont(latestPrefs.fontFamily)
            val fontFaceCss = fontManager.buildReaderFontFaceCss(latestPrefs.fontFamily)
            val initialOverview = _uiState.value.hudVisible
            val styled = withContext(Dispatchers.Default) {
                buildStyledReaderHtml(
                    chapterTitle = unitLabel,
                    chapterBodyHtml = rawHtml,
                    preferences = latestPrefs,
                    highlights = highlights,
                    startAtEnd = openChapterAtEnd,
                    initialPageFraction = openChapterInitialFraction,
                    initialPageOffset = openChapterInitialPageOffset,
                    installedFont = installedFont,
                    customFontFaceCss = fontFaceCss,
                    prevChapter = prevChapter,
                    nextChapter = nextChapter,
                    initialHudOverview = initialOverview,
                )
            }
            latestRawHtml = rawHtml
            latestPrevChapter = prevChapter
            latestNextChapter = nextChapter
            latestHighlights = highlights
            skipNextHighlightHtmlRebuild = false
            _uiState.update { it.copy(styledHtml = styled) }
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
