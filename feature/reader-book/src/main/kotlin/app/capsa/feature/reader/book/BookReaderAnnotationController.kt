package app.capsa.feature.reader.book

import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Annotation
import app.capsa.core.model.AnnotationType
import app.capsa.core.model.Chapter
import app.capsa.core.model.UuidV7
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

internal class BookReaderAnnotationController(
    private val workId: String,
    private val repository: CapsaRepository,
    private val scope: CoroutineScope,
    private val currentStateProvider: () -> BookReaderUiState,
    private val chaptersProvider: () -> List<Chapter>,
    private val annotationsProvider: () -> List<Annotation>,
    private val updateCachedAnnotations: (List<Annotation>) -> Unit,
    private val onSkipNextHtmlRebuild: () -> Unit,
    private val onInlineNoteUpdated: (Annotation) -> Unit,
    private val onInlineNoteCleared: () -> Unit,
    private val onFeedback: (String) -> Unit,
) {

    fun toggleBookmark() {
        val state = currentStateProvider()
        val existing = findCurrentBookmark(annotationsProvider(), state.currentIndex)
        scope.launch {
            if (existing != null) {
                repository.softDeleteAnnotation(existing.id)
                onFeedback("Bookmark removed")
            } else {
                saveWithFeedback(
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
        onSkipNextHtmlRebuild()
        scope.launch {
            saveWithFeedback(
                type = type,
                quote = quote.takeIf { it.isNotBlank() },
                note = note.takeIf { it.isNotBlank() },
                colorHex = colorHex,
                feedbackMessage = msg,
            )
        }
    }

    fun findExistingAnnotationForSelection(selection: ReaderTextSelection): Annotation? {
        val byId = selection.activeAnnotationId?.let { id ->
            annotationsProvider().firstOrNull { it.id == id }
        }
        if (byId != null) return byId
        val matches = findMatchingHighlightAnnotations(selection)
        return matches.firstOrNull { !it.noteText.isNullOrBlank() } ?: matches.firstOrNull()
    }

    fun addSelectionNote(
        selection: ReaderTextSelection?,
        quote: String,
        note: String,
        colorHex: String,
    ): String {
        val cleanNote = note.trim()
        val matches = selection?.let(::findMatchingHighlightAnnotations).orEmpty()
        onSkipNextHtmlRebuild()
        if (matches.isNotEmpty()) {
            val primary = matches.first()
            val updated = primary.copy(
                type = AnnotationType.NOTE,
                noteText = cleanNote,
                colorHex = colorHex,
                updatedAt = System.currentTimeMillis(),
            )
            updateCachedAnnotations(
                annotationsProvider().map { if (it.id == updated.id) updated else it },
            )
            scope.launch {
                repository.upsertAnnotation(updated)
                onFeedback("Note saved")
            }
            return updated.id
        }
        val state = currentStateProvider()
        val now = System.currentTimeMillis()
        val newId = UuidV7.generate(now)
        val optimistic = Annotation(
            id = newId,
            workId = workId,
            chapterId = chaptersProvider().getOrNull(state.currentIndex)?.id,
            type = AnnotationType.NOTE,
            locatorJson = buildLocatorJson(state.currentIndex + 1, state.overallProgressFraction),
            quoteText = quote.takeIf { it.isNotBlank() },
            noteText = cleanNote.takeIf { it.isNotBlank() },
            colorHex = colorHex,
            createdAt = now,
            updatedAt = now,
        )
        updateCachedAnnotations(listOf(optimistic) + annotationsProvider())
        scope.launch {
            repository.upsertAnnotation(optimistic)
            onFeedback("Note saved")
        }
        return newId
    }

    fun updateInlineNote(
        annotation: Annotation,
        newNoteText: String,
        newColorHex: String,
    ) {
        val trimmed = newNoteText.trim()
        if (trimmed.isEmpty()) return
        val updated = annotation.copy(
            noteText = trimmed,
            colorHex = newColorHex,
            updatedAt = System.currentTimeMillis(),
        )
        onSkipNextHtmlRebuild()
        updateCachedAnnotations(
            annotationsProvider().map { if (it.id == updated.id) updated else it },
        )
        onInlineNoteUpdated(updated)
        scope.launch {
            repository.upsertAnnotation(updated)
            onFeedback("Note updated")
        }
    }

    fun deleteInlineNote(annotationId: String) {
        onSkipNextHtmlRebuild()
        updateCachedAnnotations(annotationsProvider().filterNot { it.id == annotationId })
        onInlineNoteCleared()
        scope.launch {
            repository.softDeleteAnnotation(annotationId)
            onFeedback("Note removed")
        }
    }

    fun toggleOrRecolorSelectionHighlight(
        selection: ReaderTextSelection,
        targetCssClass: String,
        targetColorHex: String,
    ): HighlightToggleResult {
        val matches = findMatchingHighlightAnnotations(selection)
        val currentCssClass = selection.activeHighlightCssClass
        val isRemoving = currentCssClass != null && currentCssClass == targetCssClass

        onSkipNextHtmlRebuild()
        if (isRemoving) {
            removeHighlightMatches(matches)
            return HighlightToggleResult(applied = false)
        }
        if (matches.isNotEmpty()) {
            return recolorHighlightMatches(matches, targetColorHex)
        }
        val state = currentStateProvider()
        val now = System.currentTimeMillis()
        val newId = UuidV7.generate(now)
        val optimistic = Annotation(
            id = newId,
            workId = workId,
            chapterId = chaptersProvider().getOrNull(state.currentIndex)?.id,
            type = AnnotationType.HIGHLIGHT,
            locatorJson = buildLocatorJson(state.currentIndex + 1, state.overallProgressFraction),
            quoteText = selection.text.takeIf { it.isNotBlank() },
            noteText = null,
            colorHex = targetColorHex,
            createdAt = now,
            updatedAt = now,
        )
        updateCachedAnnotations(listOf(optimistic) + annotationsProvider())
        scope.launch {
            repository.upsertAnnotation(optimistic)
            onFeedback("Highlight saved")
        }
        return HighlightToggleResult(applied = true, annotationId = newId, hasNote = false)
    }

    fun saveDictionaryAnnotation(word: String, definition: String, asHighlight: Boolean) {
        val type = if (asHighlight) AnnotationType.HIGHLIGHT else AnnotationType.NOTE
        val colorHex = if (asHighlight) DEFAULT_HIGHLIGHT_HEX else VOCAB_NOTE_HEX
        val feedback = if (asHighlight) {
            "Saved '$word' to Highlights"
        } else {
            "Added vocabulary note for '$word'"
        }
        scope.launch {
            saveWithFeedback(
                type = type,
                quote = word,
                note = definition.take(MAX_SAVED_DEFINITION_CHARS),
                colorHex = colorHex,
                feedbackMessage = feedback,
            )
        }
    }

    fun deleteAnnotation(annotationId: String) {
        scope.launch { repository.softDeleteAnnotation(annotationId) }
    }

    private fun removeHighlightMatches(matches: List<Annotation>) {
        if (matches.isNotEmpty()) {
            val idsToRemove = matches.mapTo(HashSet()) { it.id }
            updateCachedAnnotations(annotationsProvider().filterNot { it.id in idsToRemove })
            scope.launch {
                matches.forEach { repository.softDeleteAnnotation(it.id) }
                onFeedback("Highlight removed")
            }
        } else {
            onFeedback("Highlight removed")
        }
    }

    private fun recolorHighlightMatches(
        matches: List<Annotation>,
        targetColorHex: String,
    ): HighlightToggleResult {
        val primary = matches.first()
        val duplicates = matches.drop(1)
        val updated = primary.copy(colorHex = targetColorHex)
        val duplicateIds = duplicates.mapTo(HashSet()) { it.id }
        updateCachedAnnotations(
            annotationsProvider()
                .filterNot { it.id in duplicateIds }
                .map { if (it.id == primary.id) updated else it },
        )
        scope.launch {
            repository.upsertAnnotation(updated)
            duplicates.forEach { repository.softDeleteAnnotation(it.id) }
            onFeedback("Highlight color updated")
        }
        return HighlightToggleResult(
            applied = true,
            annotationId = primary.id,
            hasNote = !primary.noteText.isNullOrBlank(),
        )
    }

    private fun findMatchingHighlightAnnotations(selection: ReaderTextSelection): List<Annotation> {
        val state = currentStateProvider()
        val chapterId = chaptersProvider().getOrNull(state.currentIndex)?.id
        val chapterLocator = """"chapter":${state.currentIndex + 1}"""
        val candidates = listOfNotNull(
            selection.activeHighlightText?.let(::normalizeQuoteForMatch),
            normalizeQuoteForMatch(selection.text),
        ).filter { it.isNotEmpty() }.distinct()
        if (candidates.isEmpty()) return emptyList()
        return annotationsProvider().filter { ann ->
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

    private suspend fun saveWithFeedback(
        type: AnnotationType,
        quote: String?,
        note: String?,
        colorHex: String,
        feedbackMessage: String,
    ) {
        val state = currentStateProvider()
        BookReaderPersistence.saveAnnotation(
            repository = repository,
            workId = workId,
            chapterId = chaptersProvider().getOrNull(state.currentIndex)?.id,
            chapterNumber = state.currentIndex + 1,
            progress = state.overallProgressFraction,
            type = type,
            quote = quote,
            note = note,
            colorHex = colorHex,
        )
        onFeedback(feedbackMessage)
    }

    private fun normalizeQuoteForMatch(raw: String): String = raw
        .replace(Regex("\\s+"), " ")
        .trim()
        .lowercase(Locale.ROOT)

    companion object {
        private const val MAX_SAVED_DEFINITION_CHARS = 480
        private const val DEFAULT_HIGHLIGHT_HEX = "#D4AF6A"
        private const val VOCAB_NOTE_HEX = "#818CF8"
    }
}
