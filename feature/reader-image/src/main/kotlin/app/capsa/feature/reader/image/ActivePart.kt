package app.capsa.feature.reader.image

import app.capsa.core.model.Chapter
import app.capsa.core.model.FileFormat
import app.capsa.core.model.SourceType
import app.capsa.core.model.WorkSource
import app.capsa.core.model.pagesOfPart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where the reader starts in a volume or chapter it moves to. */
internal enum class PartStart { SAVED, BEGINNING, END }

/**
 * The source that holds [chapter]: a title can have many files. A file that no chapter points to is another copy of a
 * title made of a single file, and is used when it was made the active one, as is the current chapter of a web series.
 */
internal fun sourceForPart(sources: List<WorkSource>, chapters: List<Chapter>, chapter: Chapter?): WorkSource? {
    val comics = sources.filter { it.format == FileFormat.CBZ && it.deletedAt == null }
    val active = comics.firstOrNull() ?: return null
    val isSingleFile = chapters.distinctBy { it.sourceId }.size <= 1
    val isActiveACopy = isSingleFile && chapters.none { it.sourceId == active.id }
    if (chapter == null || active.sourceType == SourceType.WEB || isActiveACopy) return active
    return comics.firstOrNull { it.id == chapter.sourceId }
}

/** The open file of the active part. Only one file is open at a time; a comic can hold thousands of pages. */
internal class OpenComicFile {
    var sourceId: String? = null
        private set
    var archive: ComicArchivePageSource? = null
        private set
    private var isFromWeb = false
    private var path: String? = null

    /** Opens the file of [source] if it is not the open one. Returns the archive to close once the screen left it. */
    suspend fun switchTo(source: WorkSource?): ComicArchivePageSource? {
        isFromWeb = source?.sourceType == SourceType.WEB
        val file = source?.let { ComicArchivePageSource.resolveLocalCbzFile(listOf(it)) }
        if (file?.absolutePath == path) {
            sourceId = source?.id
            return null
        }
        val opened = file?.let { withContext(Dispatchers.IO) { ComicArchivePageSource.open(it) } }
        val previous = archive
        archive = opened
        path = file?.absolutePath
        sourceId = source?.id
        return previous
    }

    /** Web chapters come and go with the website, so only a file of the library can be cut. */
    fun canCut(chapter: Chapter?): Boolean =
        !isFromWeb && archive != null && chapter != null && chapter.sourceId == sourceId

    /** The pages of [chapter] in the open file, or all of them when the file is not cut. */
    fun pagesOf(chapter: Chapter?, chapters: List<Chapter>): IntRange {
        val count = archive?.pages?.size ?: 0
        if (chapter == null || chapter.sourceId != sourceId) return 0 until count
        return pagesOfPart(chapter, chapters, count)
    }
}
