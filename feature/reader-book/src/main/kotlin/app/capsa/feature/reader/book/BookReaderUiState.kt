package app.capsa.feature.reader.book

import android.content.Context
import app.capsa.core.model.Annotation
import app.capsa.core.model.AnnotationType
import app.capsa.core.model.BookChapterEntry
import app.capsa.core.model.BookReaderEngine
import app.capsa.core.model.BookReaderPreferences
import app.capsa.core.model.BookSearchHit
import app.capsa.core.model.Chapter
import app.capsa.core.model.FileFormat
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import app.capsa.feature.reader.book.dictionary.InstalledDictionaryPack
import app.capsa.feature.reader.book.translation.ActiveTranslationPopover
import java.util.Locale

internal data class BookReaderUiState(
    val activeContent: ActiveBookContent = ActiveBookContent.Loading,
    val bookTitle: String = "Loading…",
    val unitLabel: String = "Ch. 1",
    val currentIndex: Int = 0,
    val totalUnits: Int = 1,
    val currentVirtualPage: Int = 0,
    val totalVirtualPages: Int = 1,
    val overallProgressFraction: Float = 0f,
    val styledHtml: String? = null,
    val readerPrefs: BookReaderPreferences = BookReaderPreferences(),
    val annotations: List<Annotation> = emptyList(),
    val isBookmarked: Boolean = false,
    val hudVisible: Boolean = false,
    val activeSheet: ReaderSheetMode = ReaderSheetMode.NONE,
    val activeSelection: ReaderTextSelection? = null,
    val activeInlineNote: ActiveInlineNote? = null,
    val activeTranslation: ActiveTranslationPopover? = null,
    val isSearchExpanded: Boolean = false,
    val searchQuery: String = "",
    val searchHits: List<BookSearchHit> = emptyList(),
    val isSearching: Boolean = false,
    val dictionaryQuery: String = "",
    val installedDictionaries: List<InstalledDictionaryPack> = emptyList(),
    val bookGlossary: List<BookGlossaryEntry> = emptyList(),
    val statusFeedback: String? = null,
    val tocEntries: List<BookChapterEntry> = emptyList(),
    val chapterPageCounts: Map<Int, Int> = emptyMap(),
    val canSearchInBook: Boolean = false,
) {
    val isPdf: Boolean
        get() = activeContent is ActiveBookContent.Pdf

    val hasReadableContent: Boolean
        get() = activeContent !is ActiveBookContent.Loading &&
            activeContent !is ActiveBookContent.Unavailable
}

internal sealed interface ActiveBookContent {
    data object Loading : ActiveBookContent

    data class Unavailable(
        val message: String,
    ) : ActiveBookContent

    data class Epub(
        val engine: BookReaderEngine,
    ) : ActiveBookContent

    data class Pdf(
        val renderer: StaticPdfRenderer,
    ) : ActiveBookContent
}

internal enum class ReaderSheetMode {
    NONE,
    TOC_AND_SEARCH,
    TYPOGRAPHY,
    NIGHT_MODE,
    DICTIONARY,
}

internal fun buildInitialUiState(
    preloaded: PreloadedBookSession?,
    requestedChapterIndex: Int,
): BookReaderUiState {
    if (preloaded == null) {
        return BookReaderUiState(currentIndex = requestedChapterIndex.coerceAtLeast(0))
    }
    val content = ActiveBookContent.Epub(preloaded.engine)
    val totalUnits = preloaded.engine.chapters.size.coerceAtLeast(1)
    val pageCounts = preloaded.dbChapters.mapIndexed { idx, ch ->
        idx to ch.pageCount.coerceAtLeast(1)
    }.toMap()
    val savedChapterPages = (preloaded.dbChapters.getOrNull(preloaded.resumeChapterIndex)?.pageCount ?: 1)
        .coerceAtLeast(1)
    val clampedPageOffset = preloaded.resumePageOffset.coerceIn(0, (savedChapterPages - 1).coerceAtLeast(0))
    val inChapterFrac = if (savedChapterPages <= 1) {
        0f
    } else {
        (clampedPageOffset.toFloat() / (savedChapterPages - 1).toFloat()).coerceIn(0f, 1f)
    }
    return BookReaderUiState(
        activeContent = content,
        bookTitle = resolveBookTitle(content, preloaded.work),
        unitLabel = preloaded.unitLabel,
        currentIndex = preloaded.resumeChapterIndex,
        totalUnits = totalUnits,
        currentVirtualPage = clampedPageOffset,
        totalVirtualPages = savedChapterPages,
        overallProgressFraction = computeOverallProgress(
            safeIndex = preloaded.resumeChapterIndex,
            totalUnits = totalUnits,
            inChapterFraction = inChapterFrac,
            content = content,
        ),
        styledHtml = preloaded.styledHtml,
        readerPrefs = preloaded.preferences,
        annotations = preloaded.annotations,
        bookGlossary = extractBookGlossaryEntries(preloaded.annotations),
        isBookmarked = findCurrentBookmark(preloaded.annotations, preloaded.resumeChapterIndex) != null,
        hudVisible = false,
        tocEntries = preloaded.engine.chapters,
        chapterPageCounts = pageCounts,
        canSearchInBook = true,
    )
}

internal data class ReaderTextSelection(
    val text: String,
    val topRatio: Float,
    val bottomRatio: Float,
    val centerXRatio: Float = 0.5f,
    val activeHighlightCssClass: String? = null,
    val activeHighlightText: String? = null,
    val activeAnnotationId: String? = null,
) {
    val isSingleWord: Boolean
        get() {
            val cleaned = text.trim { !it.isLetterOrDigit() && it != '\'' && it != '-' }
            return cleaned.isNotEmpty() && cleaned.length <= 40 && !cleaned.any { it.isWhitespace() }
        }

    val cleanLookupWord: String
        get() = text.trim { !it.isLetterOrDigit() && it != '\'' && it != '-' }
}

internal data class ActiveInlineNote(
    val annotation: Annotation,
    val topRatio: Float,
    val bottomRatio: Float,
    val centerXRatio: Float,
)

internal data class HighlightToggleResult(
    val applied: Boolean,
    val annotationId: String? = null,
    val hasNote: Boolean = false,
)

data class ChapterHighlightDecoration(
    val annotationId: String,
    val quoteText: String,
    val cssClass: String,
    val hasNote: Boolean = false,
)

data class NeighborChapterPreview(
    val title: String,
    val bodyHtml: String,
    val highlights: List<ChapterHighlightDecoration> = emptyList(),
)

internal data class BookPageLocation(
    val chapterIndex: Int,
    val pageInChapter: Int,
    val chapterPageCount: Int,
    val bookPageIndex: Int,
    val bookTotalPages: Int,
) {
    val chapterFraction: Float
        get() = if (chapterPageCount <= 1) {
            0f
        } else {
            (pageInChapter.toFloat() / (chapterPageCount - 1).toFloat()).coerceIn(0f, 1f)
        }
}

internal fun computeBookTotalPages(
    totalUnits: Int,
    currentIndex: Int,
    currentChapterPages: Int,
    chapterPageCounts: Map<Int, Int>,
): Int {
    val units = totalUnits.coerceAtLeast(1)
    var total = 0
    for (i in 0 until units) {
        total += chapterPagesAt(i, currentIndex, currentChapterPages, chapterPageCounts)
    }
    return total.coerceAtLeast(1)
}

internal fun computeBookCurrentPageIndex(
    currentIndex: Int,
    currentVirtualPage: Int,
    currentChapterPages: Int,
    chapterPageCounts: Map<Int, Int>,
): Int {
    var before = 0
    for (i in 0 until currentIndex.coerceAtLeast(0)) {
        before += chapterPagesAt(i, currentIndex, currentChapterPages, chapterPageCounts)
    }
    val safePage = currentVirtualPage.coerceIn(0, (currentChapterPages - 1).coerceAtLeast(0))
    return before + safePage
}

internal fun resolveBookPageLocation(
    targetBookPage: Int,
    totalUnits: Int,
    currentIndex: Int,
    currentChapterPages: Int,
    chapterPageCounts: Map<Int, Int>,
): BookPageLocation {
    val units = totalUnits.coerceAtLeast(1)
    val bookTotal = computeBookTotalPages(units, currentIndex, currentChapterPages, chapterPageCounts)
    val clampedTarget = targetBookPage.coerceIn(0, (bookTotal - 1).coerceAtLeast(0))
    var remaining = clampedTarget
    for (i in 0 until units) {
        val count = chapterPagesAt(i, currentIndex, currentChapterPages, chapterPageCounts)
        if (remaining < count || i == units - 1) {
            return BookPageLocation(
                chapterIndex = i,
                pageInChapter = remaining.coerceIn(0, (count - 1).coerceAtLeast(0)),
                chapterPageCount = count,
                bookPageIndex = clampedTarget,
                bookTotalPages = bookTotal,
            )
        }
        remaining -= count
    }
    return BookPageLocation(0, 0, 1, 0, bookTotal)
}

private fun chapterPagesAt(
    chapterIndex: Int,
    currentIndex: Int,
    currentChapterPages: Int,
    chapterPageCounts: Map<Int, Int>,
): Int = if (chapterIndex == currentIndex) {
    currentChapterPages.coerceAtLeast(1)
} else {
    (chapterPageCounts[chapterIndex] ?: 1).coerceAtLeast(1)
}

internal fun highlightColorHexToCssClass(colorHex: String?): String =
    when (colorHex?.uppercase(Locale.ROOT)) {
        "#7FA68E" -> "annotation-sage"
        "#818CF8" -> "annotation-indigo"
        "#E06C62" -> "annotation-crimson"
        else -> "annotation-amber"
    }

internal data class BookGlossaryEntry(
    val annotationId: String,
    val term: String,
    val definition: String,
)

internal data class EngineInput(
    val work: Work?,
    val dbChapters: List<Chapter>,
    val primarySource: WorkSource?,
) {
    fun toEngineInputKey(): EngineInputKey = EngineInputKey(
        workId = work?.id,
        title = work?.title,
        chapterCount = dbChapters.size,
        sourceId = primarySource?.id,
        localCachePath = primarySource?.localCachePath,
        uriOrRemoteId = primarySource?.uriOrRemoteId,
    )
}

internal fun PreloadedBookSession.toEngineInputKey(): EngineInputKey = EngineInputKey(
    workId = work.id,
    title = work.title,
    chapterCount = dbChapters.size,
    sourceId = primarySource.id,
    localCachePath = primarySource.localCachePath,
    uriOrRemoteId = primarySource.uriOrRemoteId,
)

internal fun BookReaderUiState.withResolvedBookContent(
    resolved: ActiveBookContent,
    work: Work?,
    unitLabel: String,
    safeIndex: Int,
    totalUnits: Int,
    clampedPageOffset: Int,
    savedChapterPages: Int,
    inChapterScrollFraction: Float,
    annotations: List<Annotation>,
): BookReaderUiState = copy(
    activeContent = resolved,
    bookTitle = resolveBookTitle(resolved, work),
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
    hudVisible = if (resolved is ActiveBookContent.Unavailable) true else hudVisible,
    isBookmarked = findCurrentBookmark(annotations, safeIndex) != null,
    tocEntries = buildTocEntries(resolved),
    canSearchInBook = resolved is ActiveBookContent.Epub,
)

internal data class EngineInputKey(
    val workId: String?,
    val title: String?,
    val chapterCount: Int,
    val sourceId: String?,
    val localCachePath: String?,
    val uriOrRemoteId: String?,
)

internal fun isBookFormat(format: FileFormat): Boolean =
    format == FileFormat.EPUB || format == FileFormat.PDF

internal fun selectPrimaryBookSource(sources: List<WorkSource>): WorkSource? =
    sources.firstOrNull { source ->
        val hasRealTarget = !source.localCachePath.isNullOrBlank() ||
            source.uriOrRemoteId.isNotBlank()
        isBookFormat(source.format) && hasRealTarget
    } ?: sources.firstOrNull { isBookFormat(it.format) }

internal suspend fun resolveActiveBookContent(
    appContext: Context,
    input: EngineInput,
): ActiveBookContent {
    val fallbackTitle = input.work?.title ?: "Untitled Book"
    val source = input.primarySource
    val candidatePath = source?.localCachePath?.takeIf { it.isNotBlank() }
        ?: source?.uriOrRemoteId.orEmpty()
    val isLocalPath = candidatePath.isNotBlank()

    return when {
        source?.format == FileFormat.PDF && isLocalPath -> {
            val pdf = StaticPdfRenderer.openFromPathOrUri(appContext, candidatePath, fallbackTitle)
            if (pdf != null && pdf.pageCount > 0) {
                ActiveBookContent.Pdf(pdf)
            } else {
                pdf?.close()
                ActiveBookContent.Unavailable(
                    "This PDF file could not be opened. Re-link a local PDF from Work Details.",
                )
            }
        }
        source?.format == FileFormat.EPUB && isLocalPath -> {
            val epub = LocalEpubReaderEngine.openFromPathOrUri(
                context = appContext,
                pathOrUri = candidatePath,
                fallbackTitle = fallbackTitle,
            )
            if (epub != null && epub.chapters.isNotEmpty()) {
                ActiveBookContent.Epub(epub)
            } else {
                epub?.close()
                ActiveBookContent.Unavailable(
                    "This EPUB file could not be opened. Re-link a local EPUB from Work Details.",
                )
            }
        }
        else -> ActiveBookContent.Unavailable(
            "No local EPUB or PDF file is linked to this work yet. Go back and link a file to read.",
        )
    }
}

internal fun closeActiveBookContent(content: ActiveBookContent) {
    when (content) {
        is ActiveBookContent.Epub -> content.engine.close()
        is ActiveBookContent.Pdf -> content.renderer.close()
        is ActiveBookContent.Unavailable,
        ActiveBookContent.Loading,
        -> Unit
    }
}

internal fun resolveInitialBookResume(
    requestedChapterIndex: Int,
    dbChapters: List<Chapter>,
    work: Work?,
    totalUnits: Int,
    isPdf: Boolean,
): Pair<Int, Int> {
    val maxUnit = (totalUnits - 1).coerceAtLeast(0)
    if (requestedChapterIndex >= 0) {
        val safeIndex = requestedChapterIndex.coerceIn(0, maxUnit)
        val chapter = dbChapters.getOrNull(safeIndex)
        val hasSavedInProgressPage = chapter != null && !chapter.isRead && chapter.currentPage > 1
        val pageOffset = if (!isPdf && hasSavedInProgressPage) chapter.currentPage - 1 else 0
        return safeIndex to pageOffset
    }
    if (isPdf) {
        val latest = dbChapters.withIndex()
            .filter { it.value.lastReadAt != null }
            .maxWithOrNull(compareBy<IndexedValue<Chapter>> { it.value.lastReadAt }.thenBy { it.index })
        val locatorPage = latest?.value?.progressLocator?.let(::extractChapterFromLocator)?.minus(1)
        val progressFallback = ((work?.progressPercent ?: 0f) * maxUnit).toInt()
        val resolvedPage = (locatorPage ?: latest?.index ?: progressFallback).coerceIn(0, maxUnit)
        return resolvedPage to 0
    }
    val recentRead = dbChapters.withIndex()
        .filter { it.value.lastReadAt != null }
        .maxWithOrNull(compareBy<IndexedValue<Chapter>> { it.value.lastReadAt }.thenBy { it.index })
    if (recentRead != null) {
        val idx = recentRead.index.coerceIn(0, maxUnit)
        val pageOffset = (recentRead.value.currentPage - 1).coerceAtLeast(0)
        return idx to pageOffset
    }
    val labelMatch = work?.currentChapterLabel?.takeIf { it.isNotBlank() }?.let { label ->
        dbChapters.indexOfFirst { it.title.equals(label, ignoreCase = true) }.takeIf { it >= 0 }
    }
    if (labelMatch != null) {
        val idx = labelMatch.coerceIn(0, maxUnit)
        val pageOffset = (dbChapters.getOrNull(idx)?.currentPage?.minus(1) ?: 0).coerceAtLeast(0)
        return idx to pageOffset
    }
    val inProgress = dbChapters.indexOfLast { it.currentPage > 0 }
    if (inProgress >= 0) {
        val idx = inProgress.coerceIn(0, maxUnit)
        return idx to (dbChapters[idx].currentPage - 1).coerceAtLeast(0)
    }
    return 0 to 0
}

internal fun resolveTotalUnits(
    content: ActiveBookContent,
    dbChapters: List<Chapter>,
): Int = when (content) {
    is ActiveBookContent.Epub -> content.engine.chapters.size.coerceAtLeast(1)
    is ActiveBookContent.Pdf -> content.renderer.pageCount.coerceAtLeast(1)
    is ActiveBookContent.Unavailable,
    ActiveBookContent.Loading,
    -> dbChapters.size.coerceAtLeast(1)
}

internal fun resolveBookTitle(content: ActiveBookContent, work: Work?): String {
    val workTitle = work?.title?.takeIf { it.isNotBlank() }
    return when (content) {
        is ActiveBookContent.Epub -> workTitle ?: content.engine.bookTitle
        is ActiveBookContent.Pdf -> workTitle ?: content.renderer.documentTitle
        is ActiveBookContent.Unavailable -> workTitle ?: "Untitled Book"
        ActiveBookContent.Loading -> workTitle ?: "Loading…"
    }
}

internal fun resolveUnitLabel(
    content: ActiveBookContent,
    safeIndex: Int,
    totalUnits: Int,
): String = when (content) {
    is ActiveBookContent.Pdf -> "Page ${safeIndex + 1} of $totalUnits"
    is ActiveBookContent.Epub -> {
        content.engine.chapters.getOrNull(safeIndex)?.title ?: "Ch. ${safeIndex + 1}"
    }
    is ActiveBookContent.Unavailable -> "No file linked"
    ActiveBookContent.Loading -> "Ch. ${safeIndex + 1}"
}

internal fun buildTocEntries(content: ActiveBookContent): List<BookChapterEntry> = when (content) {
    is ActiveBookContent.Epub -> content.engine.chapters
    is ActiveBookContent.Pdf -> List(content.renderer.pageCount) { idx ->
        BookChapterEntry(index = idx, title = "Page ${idx + 1}", href = "pdf://$idx")
    }
    is ActiveBookContent.Unavailable,
    ActiveBookContent.Loading,
    -> emptyList()
}

internal fun computeOverallProgress(
    safeIndex: Int,
    totalUnits: Int,
    inChapterFraction: Float,
    content: ActiveBookContent,
): Float {
    if (totalUnits <= 0) return 0f
    return if (content is ActiveBookContent.Pdf) {
        ((safeIndex + 1).toFloat() / totalUnits.toFloat()).coerceIn(0f, 1f)
    } else {
        val base = safeIndex.toFloat() / totalUnits.toFloat()
        val within = inChapterFraction.coerceIn(0f, 1f) / totalUnits.toFloat()
        (base + within).coerceIn(0f, 1f)
    }
}

internal fun findCurrentBookmark(
    annotations: List<Annotation>,
    safeIndex: Int,
): Annotation? {
    val targetLocator = """"chapter":${safeIndex + 1}"""
    return annotations.firstOrNull {
        it.type == AnnotationType.BOOKMARK && it.locatorJson.contains(targetLocator)
    }
}

internal fun computeChapterHighlights(
    annotations: List<Annotation>,
    safeIndex: Int,
    dbChapters: List<Chapter>,
): List<ChapterHighlightDecoration> {
    val chapterId = dbChapters.getOrNull(safeIndex)?.id
    val chapterLocator = """"chapter":${safeIndex + 1}"""
    return annotations
        .filter { annotation ->
            val isHighlightOrNote = annotation.type == AnnotationType.HIGHLIGHT ||
                annotation.type == AnnotationType.NOTE
            val isGlossary = isGlossaryAnnotation(annotation)
            val matchesChapter = chapterId == null ||
                annotation.chapterId == chapterId ||
                annotation.locatorJson.contains(chapterLocator)
            isHighlightOrNote && !isGlossary && matchesChapter
        }
        .mapNotNull { ann ->
            val quote = ann.quoteText?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            ChapterHighlightDecoration(
                annotationId = ann.id,
                quoteText = quote,
                cssClass = highlightColorHexToCssClass(ann.colorHex),
                hasNote = !ann.noteText.isNullOrBlank(),
            )
        }
}

internal fun buildLocatorJson(chapterNumber: Int, progress: Float): String {
    val formattedProgress = "%.3f".format(Locale.ROOT, progress)
    return """{"chapter":$chapterNumber,"progression":$formattedProgress}"""
}

internal fun extractChapterFromLocator(locatorJson: String): Int? {
    val match = Regex(""""chapter"\s*:\s*(\d+)""").find(locatorJson) ?: return null
    return match.groupValues.getOrNull(1)?.toIntOrNull()
}

internal fun buildGlossaryLocatorJson(term: String): String {
    val escaped = term.trim().replace("\\", "\\\\").replace("\"", "\\\"")
    return """{"glossary":true,"term":"$escaped"}"""
}

internal fun isGlossaryAnnotation(annotation: Annotation): Boolean =
    annotation.type == AnnotationType.NOTE &&
        annotation.locatorJson.contains(""""glossary":true""")

internal fun extractBookGlossaryEntries(annotations: List<Annotation>): List<BookGlossaryEntry> =
    annotations
        .filter(::isGlossaryAnnotation)
        .mapNotNull { ann ->
            val term = ann.quoteText?.trim().orEmpty()
            val def = ann.noteText?.trim().orEmpty()
            if (term.isEmpty() || def.isEmpty()) {
                null
            } else {
                BookGlossaryEntry(annotationId = ann.id, term = term, definition = def)
            }
        }
        .sortedBy { it.term.lowercase(Locale.ROOT) }
