package app.capsa.source.local

import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Chapter
import app.capsa.core.model.MediaType
import app.capsa.core.model.SourceType
import app.capsa.core.model.UuidV7
import app.capsa.core.model.Work
import app.capsa.core.model.mergeParts
import app.capsa.core.model.overallProgress
import kotlinx.coroutines.flow.first
import java.io.File

/** Where an imported comic goes: a title that is in the library already, and the rows to save there. */
internal class ComicDestination(val work: Work, val parts: List<Chapter>)

/** The title that [imported] continues, or null if it starts a new one. */
internal suspend fun findDestination(
    repository: CapsaRepository,
    imported: Work,
    parts: List<Chapter>,
    isNumbered: Boolean,
): ComicDestination? {
    val inOnePiece = listOf(parts.first().copy(pageCount = parts.sumOf { it.pageCount }))
    findWorkMissingItsFile(repository, imported, parts)?.let { return destination(repository, it, parts) }
    // Its file was not cut when it was first imported, and its reading position counts from the first page.
    val uncut = if (parts.size > 1) findWorkMissingItsFile(repository, imported, inOnePiece) else null
    if (uncut != null) return destination(repository, uncut, inOnePiece)
    if (!isNumbered) return null

    val key = ComicNames.seriesKey(imported.title)
    return repository.observeAllWorks().first()
        .filter { it.mediaType != MediaType.BOOK && ComicNames.seriesKey(it.title) == key }
        .mapNotNull { destination(repository, it, parts) }
        .maxByOrNull { repository.getChaptersForWork(it.work.id).size }
}

/** Null when [parts] bring nothing new to [work], or when it is followed on a website. */
private suspend fun destination(repository: CapsaRepository, work: Work, parts: List<Chapter>): ComicDestination? {
    val existing = repository.getChaptersForWork(work.id)
    val sources = repository.getSourcesForWork(work.id)
    if (existing.isEmpty() || sources.any { it.sourceType == SourceType.WEB }) return null
    val merged = mergeParts(existing, parts, sources.mapTo(HashSet()) { it.id })
    return if (merged.isEmpty()) null else ComicDestination(work, merged.map { it.copy(workId = work.id) })
}

/** New volumes lower the percentage read. The status stays: only the reader decides if a title is finished. */
fun Work.withPartsAdded(before: List<Chapter>, after: List<Chapter>): Work {
    val knownIds = before.mapTo(HashSet()) { it.id }
    val (known, added) = after.partition { it.id in knownIds }
    if (added.isEmpty()) return this
    return copy(progressPercent = progressPercent * overallProgress(known + added, known.size, 0f))
}

/** Reads the parts of a comic already stored in the library, to link it to a title the user chose. */
class ComicFileReader internal constructor(private val extracted: ExtractedMetadata) {
    constructor(libraryFile: File, displayName: String, coverTargetFile: File) :
        this(ComicPdfMetadataExtractor.extractCbz(libraryFile, displayName, coverTargetFile))

    val coverPath: String? get() = extracted.coverLocalPath

    /**
     * The rows to save. Empty when [existing] has the same part with a file of its own. A file without any number is
     * another copy of a title with a single file, and the next part of a longer series.
     */
    fun partsFor(
        workId: String,
        sourceId: String,
        displayName: String,
        existing: List<Chapter>,
        liveSourceIds: Set<String>,
    ): List<Chapter> {
        val parts = extracted.toChapters(workId, sourceId, System.currentTimeMillis())
        if (existing.isEmpty()) return parts
        if (extracted.isNumbered) return mergeParts(existing, parts, liveSourceIds)
        val part = parts.single()
        val waiting = existing.singleOrNull { it.sourceId !in liveSourceIds }
        val last = existing.last()
        return when {
            waiting != null -> listOf(waiting.copy(sourceId = sourceId, firstPage = 0, pageCount = part.pageCount))
            existing.size == 1 -> emptyList()
            else -> listOf(
                part.copy(
                    volume = last.volume,
                    number = (last.number ?: 0f) + 1f,
                    title = LocalImportSupport.stripExtension(displayName),
                ),
            )
        }
    }
}

internal fun ExtractedMetadata.toChapters(workId: String, sourceId: String, now: Long): List<Chapter> {
    val parts = chapters.ifEmpty {
        listOf(
            ExtractedChapter(
                number = chapterNumber ?: 1f,
                volume = volumeNumber,
                title = initialChapterLabel ?: title,
                pageCount = pageCount,
                locator = null,
            ),
        )
    }
    return parts.map { part ->
        Chapter(
            id = UuidV7.generate(now),
            workId = workId,
            sourceId = sourceId,
            number = part.number,
            volume = part.volume,
            title = part.title,
            firstPage = part.firstPage,
            pageCount = part.pageCount,
            progressLocator = part.locator,
            updatedAt = now,
        )
    }
}
