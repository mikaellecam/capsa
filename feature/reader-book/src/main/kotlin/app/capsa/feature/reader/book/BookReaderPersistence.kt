package app.capsa.feature.reader.book

import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Annotation
import app.capsa.core.model.AnnotationType
import app.capsa.core.model.Chapter
import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingSession
import app.capsa.core.model.UuidV7
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object BookReaderPersistence {

    internal suspend fun saveAnnotation(
        repository: CapsaRepository,
        workId: String,
        chapterId: String?,
        chapterNumber: Int,
        progress: Float,
        type: AnnotationType,
        quote: String?,
        note: String?,
        colorHex: String,
        annotationId: String? = null,
    ): Annotation {
        val now = System.currentTimeMillis()
        val record = Annotation(
            id = annotationId ?: UuidV7.generate(now),
            workId = workId,
            chapterId = chapterId,
            type = type,
            locatorJson = buildLocatorJson(chapterNumber = chapterNumber, progress = progress),
            quoteText = quote,
            noteText = note,
            colorHex = colorHex,
            createdAt = now,
            updatedAt = now,
        )
        repository.upsertAnnotation(record)
        return record
    }

    internal suspend fun upsertGlossaryTerm(
        repository: CapsaRepository,
        workId: String,
        existingAnnotation: Annotation?,
        term: String,
        definition: String,
        colorHex: String,
    ) {
        val now = System.currentTimeMillis()
        val cleanTerm = term.trim()
        val cleanDef = definition.trim()
        if (cleanTerm.isEmpty() || cleanDef.isEmpty()) return
        val record = existingAnnotation?.copy(
            locatorJson = buildGlossaryLocatorJson(cleanTerm),
            quoteText = cleanTerm,
            noteText = cleanDef,
            updatedAt = now,
        ) ?: Annotation(
            id = UuidV7.generate(now),
            workId = workId,
            chapterId = null,
            type = AnnotationType.NOTE,
            locatorJson = buildGlossaryLocatorJson(cleanTerm),
            quoteText = cleanTerm,
            noteText = cleanDef,
            colorHex = colorHex,
            createdAt = now,
            updatedAt = now,
        )
        repository.upsertAnnotation(record)
    }

    /** Records where the reader is now, which may be earlier than before. A finished chapter stays finished. */
    internal fun chapterAtPosition(
        chapter: Chapter,
        safeIndex: Int,
        safePageNum: Int,
        safeTotal: Int,
        progress: Float,
        now: Long,
    ): Chapter = chapter.copy(
        pageCount = safeTotal,
        currentPage = safePageNum,
        isRead = chapter.isRead || safePageNum >= safeTotal,
        progressLocator = buildLocatorJson(safeIndex + 1, progress),
        lastReadAt = now,
        updatedAt = now,
    )

    internal suspend fun saveLightweightProgress(
        repository: CapsaRepository,
        workId: String,
        chapter: Chapter?,
        safeIndex: Int,
        virtualPageIndex: Int,
        totalVirtualPages: Int,
        progress: Float,
        currentWorkProgress: Float,
        unitLabel: String,
    ): Chapter? {
        // The percentage never drops, but the chapter shown in the library follows the reader back.
        val furthest = maxOf(progress, currentWorkProgress)
        if (furthest > 0f) repository.updateWorkProgress(workId, furthest, unitLabel)
        if (chapter == null) return null
        val safeTotal = totalVirtualPages.coerceAtLeast(1)
        val safePageNum = (virtualPageIndex + 1).coerceIn(1, safeTotal)
        val updated = chapterAtPosition(
            chapter = chapter,
            safeIndex = safeIndex,
            safePageNum = safePageNum,
            safeTotal = safeTotal,
            progress = progress,
            now = System.currentTimeMillis(),
        )
        repository.upsertChapters(listOf(updated))
        return updated
    }

    internal suspend fun syncEpubChaptersMetadata(
        repository: CapsaRepository,
        engine: LocalEpubReaderEngine,
        dbChapters: List<Chapter>,
    ) = withContext(Dispatchers.IO) {
        if (dbChapters.isEmpty() || engine.chapters.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        // Estimating takes a while, so do it before reading the rows again: pages turned meanwhile must survive.
        val estimates = dbChapters.mapIndexed { idx, chapter ->
            if (chapter.pageCount <= 1) engine.estimateChapterPageCount(idx).coerceAtLeast(1) else 1
        }
        val current = repository.getChaptersForWork(dbChapters.first().workId)
        val updated = current.mapIndexedNotNull { idx, chapter ->
            val parsed = engine.chapters.getOrNull(idx) ?: return@mapIndexedNotNull null
            val needsTitle = chapter.title.startsWith("Chapter ", ignoreCase = true) &&
                parsed.title != chapter.title
            val needsPageEstimate = chapter.pageCount <= 1
            val estimatedPages = if (needsPageEstimate) {
                estimates.getOrElse(idx) { 1 }
            } else {
                chapter.pageCount
            }
            val pageChanged = estimatedPages != chapter.pageCount
            val shouldMarkRead = !chapter.isRead && chapter.currentPage >= estimatedPages && estimatedPages >= 1
            if (!needsTitle && !pageChanged && !shouldMarkRead) return@mapIndexedNotNull null
            chapter.copy(
                title = if (needsTitle) parsed.title else chapter.title,
                pageCount = estimatedPages,
                currentPage = chapter.currentPage.coerceIn(0, estimatedPages),
                isRead = chapter.isRead || shouldMarkRead,
                updatedAt = now,
            )
        }
        if (updated.isNotEmpty()) {
            repository.upsertChapters(updated)
        }
    }

    internal fun persistSessionAsync(
        repository: CapsaRepository,
        workId: String,
        sessionStartMs: Long,
        initialProgressFraction: Float,
        currentWorkProgress: Float,
        mediaType: MediaType,
        matchingChapter: Chapter?,
        state: BookReaderUiState,
    ) {
        val endedAt = System.currentTimeMillis()
        val durationSeconds = ((endedAt - sessionStartMs) / 1000L).coerceAtLeast(1L)
        val progressToSave = state.overallProgressFraction
        val indexToSave = state.currentIndex
        val delta = (progressToSave - initialProgressFraction).coerceAtLeast(0.01f)
        val isPdf = state.activeContent is ActiveBookContent.Pdf
        val safeTotalPages = (if (isPdf) state.totalUnits else state.totalVirtualPages).coerceAtLeast(1)
        val pageIndex = if (isPdf) state.currentIndex else state.currentVirtualPage
        val safePageNum = (pageIndex + 1).coerceIn(1, safeTotalPages)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                if (progressToSave > currentWorkProgress) {
                    repository.updateWorkProgress(workId, progressToSave, state.unitLabel)
                }
                val updatedChapter = matchingChapter?.let {
                    chapterAtPosition(
                        chapter = it,
                        safeIndex = indexToSave,
                        safePageNum = safePageNum,
                        safeTotal = safeTotalPages,
                        progress = progressToSave,
                        now = endedAt,
                    )
                }
                if (updatedChapter != null) {
                    repository.upsertChapters(listOf(updatedChapter))
                }
                repository.recordSession(
                    ReadingSession(
                        id = UuidV7.generate(endedAt),
                        workId = workId,
                        mediaType = mediaType,
                        startedAt = sessionStartMs,
                        endedAt = endedAt,
                        durationSeconds = durationSeconds,
                        pagesOrPercentDelta = delta,
                    ),
                )
            }
        }
    }
}
