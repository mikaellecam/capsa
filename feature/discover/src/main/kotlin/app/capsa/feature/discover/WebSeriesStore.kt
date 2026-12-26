package app.capsa.feature.discover

import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.Chapter
import app.capsa.core.model.FileFormat
import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SourceType
import app.capsa.core.model.UuidV7
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.UUID

/** A web chapter that has been fetched and checked. */
internal class LoadedWebChapter(
    val chapter: WebChapter,
    val comic: File,
    val cover: File,
    val report: SecurityReport,
    val isStrip: Boolean,
    val pageCount: Int,
) {
    val mediaType: MediaType = if (isStrip) MediaType.WEBTOON else MediaType.MANGA
    val number: Float? = parseWebSeriesTitle(chapter.title).number

    /** Says so when pages are missing, since the reader cannot tell. */
    val label: String = buildString {
        append(number?.let { "Chapter ${it.toString().removeSuffix(".0")}" } ?: siteOf(chapter.url))
        val missing = chapter.images.size - pageCount
        if (missing > 0) append(" · $missing pages missing")
    }

    fun toSource(id: String, workId: String) = WorkSource(
        id = id,
        workId = workId,
        sourceType = SourceType.WEB,
        displayName = chapter.title.ifBlank { siteOf(chapter.url) },
        uriOrRemoteId = chapter.url,
        format = FileFormat.CBZ,
        localCachePath = comic.absolutePath,
        securityStatus = report.status,
        securitySummary = report.summary,
    )

    fun toChapter(id: String, workId: String, sourceId: String) = Chapter(
        id = id,
        workId = workId,
        sourceId = sourceId,
        number = number,
        title = label,
        pageCount = pageCount,
    )
}

/**
 * Keeps web chapters. One that belongs to a followed series moves that series along in the library; any other goes to
 * the online library, which is gone when the app closes. A series has one chapter row: the chapter being read.
 */
internal class WebSeriesStore(private val library: CapsaRepository) {

    /** Returns the id to open. */
    suspend fun save(loaded: LoadedWebChapter, openedFor: String?): String {
        val followed = findFollowedSeries(loaded.chapter, library.getLiveWebSources(), openedFor)
        val work = followed?.let { library.getWork(it.workId) }
        return if (followed != null && work != null) moveAlong(loaded, followed, work) else saveOnline(loaded)
    }

    private suspend fun moveAlong(loaded: LoadedWebChapter, followed: WorkSource, work: Work): String {
        val previous = library.getChaptersForWork(work.id).firstOrNull { it.sourceId == followed.id }
        val reached = previous?.takeIf { isSameChapter(loaded.chapter, followed) }
        val chapter = reached?.copy(title = loaded.label, pageCount = loaded.pageCount)
            ?: loaded.toChapter(previous?.id ?: UuidV7.generate(), work.id, followed.id)
        library.upsertChapters(listOf(chapter))
        library.upsertSource(loaded.toSource(followed.id, work.id))
        val current = work.copy(mediaType = loaded.mediaType, currentChapterLabel = loaded.label)
        library.upsertWork(
            if (reached != null) {
                current
            } else {
                current.copy(
                    progressPercent = 0f,
                    status = if (work.status == ReadingStatus.COMPLETED) ReadingStatus.READING else work.status,
                )
            },
        )
        return work.id
    }

    private suspend fun saveOnline(loaded: LoadedWebChapter): String {
        val online = library.online
        val id = CapsaRepository.ONLINE_WORK_PREFIX + UUID.nameUUIDFromBytes(loaded.chapter.url.encodeToByteArray())
        online.upsertSource(loaded.toSource(id, id))
        if (online.getChaptersForWork(id).isEmpty()) {
            online.upsertChapters(listOf(loaded.toChapter(id, id, id)))
        }
        online.upsertWork(
            (online.getWork(id) ?: Work(id = id, mediaType = loaded.mediaType, title = "")).copy(
                mediaType = loaded.mediaType,
                title = parseWebSeriesTitle(loaded.chapter.title).series.ifBlank { siteOf(loaded.chapter.url) },
                coverLocalPath = loaded.cover.absolutePath,
                currentChapterLabel = loaded.label,
            ),
        )
        return id
    }

    /**
     * Puts the series of an online chapter in the library, at the page reached. [match] fills in its details; without
     * one it is saved as [title] with the site's picture. Returns the id to open, or null if the chapter is gone.
     */
    suspend fun follow(onlineId: String, title: String, match: CatalogSearchItem?, coversDir: File): String? {
        val online = library.online
        val read = online.getWork(onlineId) ?: return null
        val source = online.getSourcesForWork(onlineId).firstOrNull() ?: return null
        val chapter = online.getChaptersForWork(onlineId).firstOrNull() ?: return null

        val known = findKnownWork(title, match)
        val details = known ?: match?.toWork() ?: Work(mediaType = read.mediaType, title = title)
        val base = if (details.coverLocalPath == null && details.coverRemoteUrl == null) {
            details.copy(coverLocalPath = read.coverLocalPath?.let { keepCover(File(it), coversDir, details.id) })
        } else {
            details
        }
        val sourceId = known?.let { work -> webSourceOf(work.id)?.id } ?: UuidV7.generate()
        val oldChapter = known?.let { work ->
            library.getChaptersForWork(work.id).firstOrNull { it.sourceId == sourceId }
        }

        library.upsertSource(source.copy(id = sourceId, workId = base.id))
        library.upsertChapters(
            listOf(chapter.copy(id = oldChapter?.id ?: UuidV7.generate(), workId = base.id, sourceId = sourceId)),
        )
        // The work goes last: it is what makes the series visible.
        library.upsertWork(
            base.copy(
                mediaType = read.mediaType,
                status = ReadingStatus.READING,
                progressPercent = read.progressPercent,
                currentChapterLabel = chapter.title,
                startedAt = base.startedAt ?: read.startedAt,
                lastReadAt = read.lastReadAt ?: System.currentTimeMillis(),
            ),
        )
        online.observeReadingSessions().first()
            .filter { it.workId == onlineId }
            .forEach { library.recordSession(it.copy(workId = base.id)) }
        return base.id
    }

    /** The same series, already followed on some site or waiting in Next Reads. Works with a file are left alone. */
    private suspend fun findKnownWork(title: String, match: CatalogSearchItem?): Work? =
        library.observeAllWorks().first().firstOrNull { work ->
            val isSame = if (match != null) {
                match.externalIds.all { (provider, id) -> work.externalIds[provider] == id }
            } else {
                work.mediaType != MediaType.BOOK && work.title.equals(title, ignoreCase = true)
            }
            isSame && library.getSourcesForWork(work.id).all { it.sourceType == SourceType.WEB }
        }

    private suspend fun webSourceOf(workId: String): WorkSource? =
        library.getSourcesForWork(workId).firstOrNull { it.sourceType == SourceType.WEB }

    private fun keepCover(cached: File, coversDir: File, workId: String): String? =
        runCatching { cached.copyTo(File(coversDir, "$workId.jpg"), overwrite = true).absolutePath }.getOrNull()
}
