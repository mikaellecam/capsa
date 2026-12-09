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

    internal suspend fun saveLightweightProgress(
        repository: CapsaRepository,
        workId: String,
        chapter: Chapter?,
        safeIndex: Int,
        virtualPageIndex: Int,
        totalVirtualPages: Int,
        progress: Float,
        unitLabel: String,
    ) {
        repository.updateWorkProgress(workId, progress, unitLabel)
        if (chapter != null) {
            val safeTotal = totalVirtualPages.coerceAtLeast(1)
            val safePageNum = (virtualPageIndex + 1).coerceIn(1, safeTotal)
            val now = System.currentTimeMillis()
            repository.upsertChapters(
                listOf(
                    chapter.copy(
                        title = unitLabel.ifBlank { chapter.title },
                        pageCount = safeTotal,
                        currentPage = safePageNum,
                        isRead = safePageNum >= safeTotal,
                        progressLocator = buildLocatorJson(safeIndex + 1, progress),
                        lastReadAt = now,
                        updatedAt = now,
                    ),
                ),
            )
        }
    }

    internal suspend fun syncEpubChaptersMetadata(
        repository: CapsaRepository,
        engine: LocalEpubReaderEngine,
        dbChapters: List<Chapter>,
    ) = withContext(Dispatchers.IO) {
        if (dbChapters.isEmpty() || engine.chapters.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val updated = dbChapters.mapIndexedNotNull { idx, chapter ->
            val parsed = engine.chapters.getOrNull(idx) ?: return@mapIndexedNotNull null
            val needsTitle = chapter.title.startsWith("Chapter ", ignoreCase = true) &&
                parsed.title != chapter.title
            val needsPageEstimate = chapter.pageCount <= 1
            val estimatedPages = if (needsPageEstimate) {
                engine.estimateChapterPageCount(idx).coerceAtLeast(1)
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
        mediaType: MediaType,
        matchingChapter: Chapter?,
        state: BookReaderUiState,
    ) {
        val endedAt = System.currentTimeMillis()
        val durationSeconds = ((endedAt - sessionStartMs) / 1000L).coerceAtLeast(1L)
        val progressToSave = state.overallProgressFraction
        val indexToSave = state.currentIndex
        val delta = (progressToSave - initialProgressFraction).coerceAtLeast(0.01f)
        val safeTotalPages = state.totalVirtualPages.coerceAtLeast(1)
        val safePageNum = (state.currentVirtualPage + 1).coerceIn(1, safeTotalPages)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                repository.updateWorkProgress(workId, progressToSave, state.unitLabel)
                if (matchingChapter != null) {
                    repository.upsertChapters(
                        listOf(
                            matchingChapter.copy(
                                pageCount = safeTotalPages,
                                currentPage = safePageNum,
                                isRead = safePageNum >= safeTotalPages,
                                progressLocator = buildLocatorJson(indexToSave + 1, progressToSave),
                                lastReadAt = endedAt,
                                updatedAt = endedAt,
                            ),
                        ),
                    )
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
