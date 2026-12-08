package app.capsa.feature.reader.book

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.fonts.CapsaFontManager
import app.capsa.core.model.Annotation
import app.capsa.core.model.AnnotationType
import app.capsa.core.model.BookReaderPreferences
import app.capsa.core.model.BookSearchHit
import app.capsa.core.model.Chapter
import app.capsa.core.model.MediaType
import app.capsa.core.model.Work
import app.capsa.feature.reader.book.dictionary.BookReaderDictionaryController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

internal class BookReaderViewModel(
    private val appContext: Context,
    private val workId: String,
    initialChapterIndex: Int,
    private val repository: CapsaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        BookReaderUiState(currentIndex = initialChapterIndex.coerceAtLeast(0)),
    )
    val uiState: StateFlow<BookReaderUiState> = _uiState.asStateFlow()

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

    private var initialProgressCaptured = false
    private var initialProgressFraction = 0f
    private var latestWork: Work? = null
    private var latestDbChapters: List<Chapter> = emptyList()
    private var latestAnnotations: List<Annotation> = emptyList()
    private var latestPrefs: BookReaderPreferences = BookReaderPreferences()
    private var latestRawHtml: String? = null
    private var latestHighlights: List<ChapterHighlightDecoration> = emptyList()
    private var skipNextHighlightHtmlRebuild = false
    private var openChapterAtEnd = false
    private var inChapterScrollFraction = 0f

    private var chapterLoadJob: Job? = null
    private var feedbackJob: Job? = null

    init {
        startObservers()
    }

    fun toggleHud() {
        _uiState.update { it.copy(hudVisible = !it.hudVisible) }
    }

    fun setActiveSheet(mode: ReaderSheetMode, initialTocSearch: String = "") {
        _uiState.update {
            it.copy(
                activeSheet = mode,
                tocInitialSearchQuery = if (mode == ReaderSheetMode.TOC_AND_SEARCH) initialTocSearch else "",
            )
        }
    }

    fun onSelectionChanged(selection: ReaderTextSelection?) {
        _uiState.update { state ->
            state.copy(
                activeSelection = selection,
                hudVisible = if (selection != null) false else state.hudVisible,
            )
        }
    }

    fun lookupWord(word: String) {
        _uiState.update {
            it.copy(
                dictionaryQuery = word,
                activeSelection = null,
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
        _uiState.update { state ->
            state.copy(
                currentVirtualPage = safePage,
                totalVirtualPages = safeTotal,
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

    fun requestNextChapter() {
        val state = _uiState.value
        if (state.currentIndex < state.totalUnits - 1) {
            openUnit(index = state.currentIndex + 1, atEnd = false)
        } else {
            showFeedback("End of book")
        }
    }

    fun requestPrevChapter() {
        val state = _uiState.value
        if (state.currentIndex > 0) {
            openUnit(index = state.currentIndex - 1, atEnd = true)
        }
    }

    fun selectUnit(index: Int) {
        openUnit(index = index, atEnd = false)
        _uiState.update { it.copy(activeSheet = ReaderSheetMode.NONE) }
    }

    fun toggleBookmark() {
        val state = _uiState.value
        val existing = findCurrentBookmark(latestAnnotations, state.currentIndex)
        viewModelScope.launch {
            if (existing != null) {
                repository.softDeleteAnnotation(existing.id)
                showFeedback("Bookmark removed")
            } else {
                saveAnnotationWithFeedback(
                    type = AnnotationType.BOOKMARK,
                    quote = state.unitLabel,
                    note = "Bookmarked in ${state.bookTitle}",
                    colorHex = DEFAULT_HIGHLIGHT_HEX,
                    feedbackMessage = "Bookmarked ${state.unitLabel}",
                )
            }
        }
    }

    fun addAnnotation(
        type: AnnotationType,
        quote: String,
        note: String,
        colorHex: String,
    ) {
        val msg = if (type == AnnotationType.HIGHLIGHT) "Highlight saved" else "Note saved"
        skipNextHighlightHtmlRebuild = true
        viewModelScope.launch {
            saveAnnotationWithFeedback(
                type = type,
                quote = quote.takeIf { it.isNotBlank() },
                note = note.takeIf { it.isNotBlank() },
                colorHex = colorHex,
                feedbackMessage = msg,
            )
        }
    }

    fun toggleOrRecolorSelectionHighlight(
        selection: ReaderTextSelection,
        targetCssClass: String,
        targetColorHex: String,
    ): Boolean {
        val matches = findMatchingHighlightAnnotations(selection)
        val currentCssClass = selection.activeHighlightCssClass
        val isRemoving = currentCssClass != null && currentCssClass == targetCssClass

        skipNextHighlightHtmlRebuild = true
        if (isRemoving) {
            if (matches.isNotEmpty()) {
                val idsToRemove = matches.mapTo(HashSet()) { it.id }
                latestAnnotations = latestAnnotations.filterNot { it.id in idsToRemove }
                viewModelScope.launch {
                    matches.forEach { repository.softDeleteAnnotation(it.id) }
                    showFeedback("Highlight removed")
                }
            } else {
                showFeedback("Highlight removed")
            }
            return false
        }

        if (matches.isNotEmpty()) {
            val primary = matches.first()
            val duplicates = matches.drop(1)
            val updated = primary.copy(colorHex = targetColorHex)
            val duplicateIds = duplicates.mapTo(HashSet()) { it.id }
            latestAnnotations = latestAnnotations
                .filterNot { it.id in duplicateIds }
                .map { if (it.id == primary.id) updated else it }
            viewModelScope.launch {
                repository.upsertAnnotation(updated)
                duplicates.forEach { repository.softDeleteAnnotation(it.id) }
                showFeedback("Highlight color updated")
            }
        } else {
            viewModelScope.launch {
                saveAnnotationWithFeedback(
                    type = AnnotationType.HIGHLIGHT,
                    quote = selection.text.takeIf { it.isNotBlank() },
                    note = null,
                    colorHex = targetColorHex,
                    feedbackMessage = "Highlight saved",
                )
            }
        }
        return true
    }

    fun resolveActiveHighlightCssClass(selection: ReaderTextSelection): String? =
        selection.activeHighlightCssClass

    private fun findMatchingHighlightAnnotations(selection: ReaderTextSelection): List<Annotation> {
        val state = _uiState.value
        val chapterId = latestDbChapters.getOrNull(state.currentIndex)?.id
        val chapterLocator = """"chapter":${state.currentIndex + 1}"""
        val candidates = listOfNotNull(
            selection.activeHighlightText?.let(::normalizeQuoteForMatch),
            normalizeQuoteForMatch(selection.text),
        ).filter { it.isNotEmpty() }.distinct()
        if (candidates.isEmpty()) return emptyList()
        return latestAnnotations.filter { ann ->
            val isHighlightOrNote = ann.type == AnnotationType.HIGHLIGHT || ann.type == AnnotationType.NOTE
            val matchesChapter = chapterId == null ||
                ann.chapterId == chapterId ||
                ann.locatorJson.contains(chapterLocator)
            val normalizedQuote = ann.quoteText?.let(::normalizeQuoteForMatch).orEmpty()
            isHighlightOrNote && !isGlossaryAnnotation(ann) && matchesChapter &&
                normalizedQuote.isNotEmpty() &&
                candidates.any { target ->
                    normalizedQuote == target ||
                        normalizedQuote.contains(target) ||
                        target.contains(normalizedQuote)
                }
        }
    }

    private fun normalizeQuoteForMatch(raw: String): String = raw
        .replace(Regex("\\s+"), " ")
        .trim()
        .lowercase(Locale.ROOT)

    fun saveDictionaryAnnotation(word: String, definition: String, asHighlight: Boolean) {
        val type = if (asHighlight) AnnotationType.HIGHLIGHT else AnnotationType.NOTE
        val colorHex = if (asHighlight) DEFAULT_HIGHLIGHT_HEX else VOCAB_NOTE_HEX
        val feedback = if (asHighlight) {
            "Saved '$word' to Highlights"
        } else {
            "Added vocabulary note for '$word'"
        }
        viewModelScope.launch {
            saveAnnotationWithFeedback(
                type = type,
                quote = word,
                note = definition.take(MAX_SAVED_DEFINITION_CHARS),
                colorHex = colorHex,
                feedbackMessage = feedback,
            )
        }
    }

    fun deleteAnnotation(annotationId: String) {
        viewModelScope.launch { repository.softDeleteAnnotation(annotationId) }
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

    private suspend fun saveAnnotationWithFeedback(
        type: AnnotationType,
        quote: String?,
        note: String?,
        colorHex: String,
        feedbackMessage: String,
    ) {
        val state = _uiState.value
        BookReaderPersistence.saveAnnotation(
            repository = repository,
            workId = workId,
            chapterId = latestDbChapters.getOrNull(state.currentIndex)?.id,
            chapterNumber = state.currentIndex + 1,
            progress = state.overallProgressFraction,
            type = type,
            quote = quote,
            note = note,
            colorHex = colorHex,
        )
        showFeedback(feedbackMessage)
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
                _uiState.update {
                    it.copy(
                        annotations = annotations,
                        bookGlossary = extractBookGlossaryEntries(annotations),
                        isBookmarked = isBookmarked,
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
        val safeIndex = _uiState.value.currentIndex.coerceIn(0, (totalUnits - 1).coerceAtLeast(0))
        val unitLabel = resolveUnitLabel(resolved, safeIndex, totalUnits)

        inChapterScrollFraction = 0f
        _uiState.update { state ->
            state.copy(
                activeContent = resolved,
                bookTitle = resolveBookTitle(resolved, input.work),
                unitLabel = unitLabel,
                currentIndex = safeIndex,
                totalUnits = totalUnits,
                currentVirtualPage = 0,
                totalVirtualPages = 1,
                overallProgressFraction = computeOverallProgress(safeIndex, totalUnits, 0f, resolved),
                styledHtml = null,
                hudVisible = if (resolved is ActiveBookContent.Unavailable) true else state.hudVisible,
                isBookmarked = findCurrentBookmark(latestAnnotations, safeIndex) != null,
                tocEntries = buildTocEntries(resolved),
                canSearchInBook = resolved is ActiveBookContent.Epub,
            )
        }
        closeActiveBookContent(previousContent)
        if (resolved is ActiveBookContent.Epub && resolved.engine is LocalEpubReaderEngine) {
            viewModelScope.launch {
                BookReaderPersistence.syncEpubChaptersMetadata(
                    repository = repository,
                    engine = resolved.engine,
                    dbChapters = input.dbChapters,
                )
            }
        }
        onUnitActivated(resolved, safeIndex, totalUnits, unitLabel)
    }

    private fun openUnit(index: Int, atEnd: Boolean) {
        val state = _uiState.value
        val safeIndex = index.coerceIn(0, (state.totalUnits - 1).coerceAtLeast(0))
        openChapterAtEnd = atEnd
        inChapterScrollFraction = 0f
        val unitLabel = resolveUnitLabel(state.activeContent, safeIndex, state.totalUnits)
        val progress = computeOverallProgress(safeIndex, state.totalUnits, 0f, state.activeContent)

        _uiState.update {
            it.copy(
                currentIndex = safeIndex,
                unitLabel = unitLabel,
                currentVirtualPage = 0,
                totalVirtualPages = 1,
                activeSelection = null,
                overallProgressFraction = progress,
                styledHtml = if (it.activeContent is ActiveBookContent.Epub) null else it.styledHtml,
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
        chapterLoadJob = viewModelScope.launch {
            val rawHtml = content.engine.loadChapterHtml(safeIndex)
            val highlights = computeChapterHighlights(latestAnnotations, safeIndex, latestDbChapters)
            val installedFont = fontManager.findInstalledFont(latestPrefs.fontFamily)
            val styled = buildStyledReaderHtml(
                chapterTitle = unitLabel,
                chapterBodyHtml = rawHtml,
                preferences = latestPrefs,
                highlights = highlights,
                startAtEnd = openChapterAtEnd,
                installedFont = installedFont,
                customFontFaceCss = fontManager.buildReaderFontFaceCss(latestPrefs.fontFamily),
            )
            latestRawHtml = rawHtml
            latestHighlights = highlights
            skipNextHighlightHtmlRebuild = false
            _uiState.update { it.copy(styledHtml = styled) }
        }
    }

    companion object {
        private const val FEEDBACK_DURATION_MS = 2200L
        private const val MAX_SAVED_DEFINITION_CHARS = 480
        private const val DEFAULT_HIGHLIGHT_HEX = "#D4AF6A"
        private const val VOCAB_NOTE_HEX = "#818CF8"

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
