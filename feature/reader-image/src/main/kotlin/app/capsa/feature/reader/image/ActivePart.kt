package app.capsa.feature.reader.image

import android.util.Log
import app.capsa.core.model.Chapter
import app.capsa.core.model.FileFormat
import app.capsa.core.model.SourceType
import app.capsa.core.model.WorkSource
import app.capsa.core.model.pagesOfPart
import app.capsa.source.server.ServerException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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

private const val PAGES_AHEAD = 4

private fun WorkSource.localFile(): File? = ComicArchivePageSource.resolveLocalCbzFile(listOf(this))

/** Null when the file is on the device. */
private fun WorkSource.idOnServer(): String? =
    uriOrRemoteId.takeIf { sourceType == SourceType.CAPSA_SERVER && localFile() == null }

/** The open file of the active part. Only one file is open at a time; a comic can hold thousands of pages. */
internal class OpenComicFile(private val serverComics: ServerComics) {
    var sourceId: String? = null
        private set
    var archive: ComicArchivePageSource? = null
        private set

    /** Why the file could not be opened, when there is something to say. */
    var problem: String? = null
        private set
    private var isOnlyHere = true

    /** A path, or an id on the server. */
    private var address: String? = null

    /** The file of the next part, once its first pages were loaded. */
    private var startedAhead: String? = null

    /** Whether opening [source] has to wait for the server. */
    fun mustWaitFor(source: WorkSource?): Boolean = source?.idOnServer().let { it != null && it != address }

    /** Opens the file of [source] if it is not the open one. Returns the archive to close once the screen left it. */
    suspend fun switchTo(source: WorkSource?): ComicArchivePageSource? {
        isOnlyHere = source?.sourceType != SourceType.WEB && source?.sourceType != SourceType.CAPSA_SERVER
        problem = null
        val file = source?.localFile()
        val idOnServer = source?.idOnServer()
        val wanted = file?.absolutePath ?: idOnServer
        if (wanted == address) {
            sourceId = source?.id
            return null
        }
        val opened = when {
            file != null -> withContext(Dispatchers.IO) { ComicArchivePageSource.open(file) }
            idOnServer != null -> openOnServer(idOnServer)
            else -> null
        }
        val previous = archive
        archive = opened
        // After a problem, the same file can be tried again.
        address = wanted.takeIf { problem == null }
        sourceId = source?.id
        return previous
    }

    private suspend fun openOnServer(id: String): ComicArchivePageSource? =
        try {
            serverComics.open(id)
        } catch (e: ServerException) {
            Log.w("CapsaServer", "Comic could not be opened", e)
            problem = e.message
            null
        }

    /** Loads the pages after [page] of a streamed file, and near its end those that start the [next] one. */
    suspend fun loadAhead(page: Int, next: WorkSource?) {
        val open = archive?.takeIf { it.isStreamed } ?: return
        open.loadAhead(page + 1..page + PAGES_AHEAD)
        val nextId = next?.idOnServer()?.takeIf { it != address && it != startedAhead }
        if (nextId == null || page + PAGES_AHEAD < open.pages.size) return
        try {
            serverComics.open(nextId).use { it.loadAhead(0 until PAGES_AHEAD) }
            startedAhead = nextId
        } catch (e: ServerException) {
            // The reader is told if it still fails when they get there.
            Log.w("CapsaServer", "The next file could not be loaded ahead", e)
        }
    }

    /** Web chapters come and go with the website, and the server decides about its own files. */
    fun canCut(chapter: Chapter?): Boolean =
        isOnlyHere && archive != null && chapter != null && chapter.sourceId == sourceId

    /** The pages of [chapter] in the open file, or all of them when the file is not cut. */
    fun pagesOf(chapter: Chapter?, chapters: List<Chapter>): IntRange {
        val count = archive?.pages?.size ?: 0
        if (chapter == null || chapter.sourceId != sourceId) return 0 until count
        return pagesOfPart(chapter, chapters, count)
    }
}
