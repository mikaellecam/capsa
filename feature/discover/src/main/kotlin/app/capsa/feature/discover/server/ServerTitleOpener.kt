package app.capsa.feature.discover.server

import android.content.Context
import android.net.Uri
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Chapter
import app.capsa.core.model.FileFormat
import app.capsa.core.model.MediaType
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SourceType
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import app.capsa.source.local.LocalFileImporter
import app.capsa.source.server.CapsaServerClient
import app.capsa.source.server.ServerFile
import app.capsa.source.server.ServerPart
import app.capsa.source.server.ServerTitleDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** What a reader needs to open something. [chapterIndex] is -1 to go on where it was left. */
internal data class ReaderTarget(val workId: String, val mediaType: MediaType, val chapterIndex: Int = -1)

/** Gets a title of the server ready for the readers. */
internal class ServerTitleOpener(
    private val library: CapsaRepository,
    private val importer: LocalFileImporter = LocalFileImporter(),
) {
    /**
     * Comics are streamed. One that is not in the library goes to the online one, which is gone when the app closes.
     * Without a [part], reading goes on where it was left.
     */
    suspend fun openComic(title: ServerTitleDetails, part: ServerPart?): ReaderTarget {
        library.getWork(title.id)?.let { return ReaderTarget(it.id, it.mediaType, library.indexOf(it.id, part)) }
        val online = library.online
        val workId = onlineIdOf(title)
        val known = online.getChaptersForWork(workId)
        online.upsertSources(title.toSources(workId))
        online.upsertChapters(title.toChapters(workId, known, now = System.currentTimeMillis()))
        val work = online.getWork(workId) ?: Work(id = workId, mediaType = title.comicType, title = title.name)
        online.upsertWork(work.copy(mediaType = title.comicType, title = title.name, authors = title.authors))
        return ReaderTarget(workId, title.comicType, online.indexOf(workId, part))
    }

    private suspend fun CapsaRepository.indexOf(workId: String, part: ServerPart?): Int =
        if (part == null) -1 else getChaptersForWork(workId).indexOfFirst { it.id == part.id }

    private fun onlineIdOf(title: ServerTitleDetails) =
        CapsaRepository.SERVER_WORK_PREFIX + UUID.nameUUIDFromBytes(title.id.encodeToByteArray())

    /** Brings what was read of [title] before it was in the library along, now that it is. */
    suspend fun keepWhatWasRead(title: ServerTitleDetails) {
        val online = library.online
        val onlineId = onlineIdOf(title)
        val read = online.getWork(onlineId)?.takeIf { it.lastReadAt != null } ?: return
        val added = library.getWork(title.id) ?: return
        library.upsertChapters(placesToKeep(online.getChaptersForWork(onlineId), library.getChaptersForWork(added.id)))
        if (read.progressPercent > added.progressPercent) {
            library.updateWorkProgress(added.id, read.progressPercent, read.currentChapterLabel)
        }
        library.markWorkStarted(added.id)
        online.observeReadingSessions().first()
            .filter { it.workId == onlineId }
            .forEach { library.recordSession(it.copy(workId = added.id)) }
    }

    /** The title of the library that already has this file. */
    suspend fun findInLibrary(file: ServerFile): ReaderTarget? =
        library.getLiveFileSources()
            .firstOrNull { it.contentHash.equals(file.hash, ignoreCase = true) && it.hasItsFile() }
            ?.let { targetOf(it.workId) }

    /** Books are downloaded into the library, through the same checks as any other file. */
    suspend fun importBook(client: CapsaServerClient, file: ServerFile, context: Context): SecurityReport {
        val folder = File(context.cacheDir, "server_downloads/${System.nanoTime()}")
        try {
            withContext(Dispatchers.IO) { folder.mkdirs() }
            val download = File(folder, safeFileName(file.name))
            client.download(file.id, download)
            return importer.importUri(context, Uri.fromFile(download), library)
        } finally {
            folder.deleteRecursively()
        }
    }

    suspend fun targetOf(workId: String): ReaderTarget? =
        library.getWork(workId)?.let { ReaderTarget(it.id, it.mediaType) }

    private suspend fun WorkSource.hasItsFile(): Boolean =
        withContext(Dispatchers.IO) { localCachePath?.let { File(it).isFile } == true }

    private suspend fun CapsaRepository.upsertSources(sources: List<WorkSource>) = sources.forEach { upsertSource(it) }
}

/** The chapters [inLibrary] that were [read] later outside it, at the place reached there. */
internal fun placesToKeep(read: List<Chapter>, inLibrary: List<Chapter>): List<Chapter> {
    val places = read.associateBy { it.id }
    return inLibrary.mapNotNull { chapter ->
        val place = places[chapter.id]?.takeIf { (it.lastReadAt ?: 0L) > (chapter.lastReadAt ?: 0L) }
        place?.let {
            chapter.copy(
                currentPage = it.currentPage,
                progressLocator = it.progressLocator,
                isRead = chapter.isRead || it.isRead,
                lastReadAt = it.lastReadAt,
            )
        }
    }
}

private val ServerTitleDetails.comicType: MediaType
    get() = if (kind == MediaType.WEBTOON) MediaType.WEBTOON else MediaType.MANGA

internal fun ServerTitleDetails.toSources(workId: String): List<WorkSource> = files.filter { it.isComic }.map {
    WorkSource(
        id = it.id,
        workId = workId,
        sourceType = SourceType.CAPSA_SERVER,
        displayName = it.name,
        uriOrRemoteId = it.id,
        // The server gives the pages of every kind of comic in the same way.
        format = FileFormat.CBZ,
        contentHash = it.hash,
    )
}

/**
 * The parts of the comics, with the place reached in those that are [known]. The known ones that the server no longer
 * has are marked as deleted.
 */
internal fun ServerTitleDetails.toChapters(workId: String, known: List<Chapter>, now: Long): List<Chapter> {
    val comics = files.filter { it.isComic }.associateBy { it.id }
    val before = known.associateBy { it.id }
    val current = parts.filter { it.fileId in comics }.map { part ->
        val file = comics[part.fileId]
        val chapter = before[part.id] ?: Chapter(id = part.id, workId = workId, sourceId = part.fileId, title = "")
        chapter.copy(
            sourceId = part.fileId,
            number = part.number,
            volume = part.volume,
            title = serverPartLabel(part, file),
            isDownloaded = false,
            firstPage = part.firstPage,
            pageCount = part.pageCount ?: file?.pageCount ?: 0,
        )
    }
    val currentIds = current.map { it.id }.toSet()
    return current + known.filter { it.id !in currentIds }.map { it.copy(deletedAt = now) }
}

/** The import falls back to the file's name when a book carries no title, so it is kept as it is where possible. */
internal fun safeFileName(name: String): String {
    val file = name.substringAfterLast('/').replace(Regex("[\\\\:*?\"<>|\\p{Cntrl}]"), " ").trim()
    val extension = file.substringAfterLast('.', "").take(8)
    val base = file.substringBeforeLast('.').trim('.', ' ').take(80).ifEmpty { "Book" }
    return if (extension.isEmpty()) base else "$base.$extension"
}
