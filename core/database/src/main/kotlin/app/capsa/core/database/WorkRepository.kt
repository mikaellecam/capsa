package app.capsa.core.database

import androidx.room.withTransaction
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.UuidV7
import app.capsa.core.model.Work
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale
import kotlin.math.roundToInt

interface WorkRepository {
    fun observeLibraryWorks(): Flow<List<Work>>
    fun observeWishlistWorks(): Flow<List<Work>>
    fun observeAllWorks(): Flow<List<Work>>
    fun observeWork(workId: String): Flow<Work?>
    suspend fun getWork(workId: String): Work?
    suspend fun upsertWork(work: Work)
    suspend fun softDeleteWork(workId: String)
    suspend fun updateWorkProgress(workId: String, progressPercent: Float, chapterLabel: String?)

    /** Moves a planned or untracked work to reading. Call it on a page turn: opening a book is not reading it. */
    suspend fun markWorkStarted(workId: String)
    suspend fun setManualWorkProgress(
        workId: String,
        progressFraction: Float,
        statusOverride: ReadingStatus? = null,
        syncChapters: Boolean = true,
    )
    suspend fun updateWorkRating(workId: String, rating: Float?)
    suspend fun updateWorkStatus(workId: String, status: ReadingStatus)
    suspend fun addCatalogItemToWishlist(item: CatalogSearchItem, note: String? = null): Work
    suspend fun reorderWishlist(orderedWorkIds: List<String>)
}

internal class RoomWorkRepository(
    private val database: CapsaDatabase,
) : WorkRepository {
    private val workDao = database.workDao()
    private val wishlistDao = database.wishlistDao()
    private val chapterDao = database.chapterDao()

    override fun observeLibraryWorks(): Flow<List<Work>> =
        workDao.observeLibraryWorks().mapRows { it.toDomain() }

    override fun observeWishlistWorks(): Flow<List<Work>> =
        wishlistDao.observeWishlistWorks().mapRows { it.toDomain() }

    override fun observeAllWorks(): Flow<List<Work>> =
        workDao.observeAllWorks().mapRows { it.toDomain() }

    override fun observeWork(workId: String): Flow<Work?> =
        workDao.observeWork(workId).map { it?.toDomain() }

    override suspend fun getWork(workId: String): Work? =
        workDao.getWorkById(workId)?.toDomain()

    override suspend fun upsertWork(work: Work) {
        workDao.upsertWork(work.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    override suspend fun softDeleteWork(workId: String) {
        workDao.softDeleteWork(workId, System.currentTimeMillis())
    }

    override suspend fun updateWorkProgress(
        workId: String,
        progressPercent: Float,
        chapterLabel: String?,
    ) {
        val normalized = if (progressPercent > 1f) {
            (progressPercent / 100f).coerceIn(0f, 1f)
        } else {
            progressPercent.coerceIn(0f, 1f)
        }
        workDao.updateProgress(
            workId = workId,
            progressPercent = normalized,
            chapterLabel = chapterLabel,
            nowMs = System.currentTimeMillis(),
        )
    }

    override suspend fun markWorkStarted(workId: String) {
        workDao.markStarted(workId = workId, nowMs = System.currentTimeMillis())
    }

    override suspend fun setManualWorkProgress(
        workId: String,
        progressFraction: Float,
        statusOverride: ReadingStatus?,
        syncChapters: Boolean,
    ) {
        val clamped = progressFraction.coerceIn(0f, 1f)
        val now = System.currentTimeMillis()
        database.withTransaction {
            val chapters = chapterDao.getChaptersForWorkOnce(workId)
            val label = when {
                clamped >= 0.999f -> "Completed"
                clamped <= 0.001f -> "Not started"
                chapters.isNotEmpty() -> {
                    val idx = ((chapters.size * clamped).roundToInt() - 1)
                        .coerceIn(0, chapters.lastIndex)
                    chapters[idx].title
                }
                else -> "${(clamped * 100f).roundToInt()}% read"
            }
            workDao.updateProgress(
                workId = workId,
                progressPercent = clamped,
                chapterLabel = label,
                nowMs = now,
            )
            if (statusOverride != null) {
                workDao.updateStatus(workId = workId, status = statusOverride.name, updatedAt = now)
            } else if (clamped > 0f) {
                workDao.markStarted(workId = workId, nowMs = now)
            }
            if (syncChapters && chapters.isNotEmpty()) {
                val readCount = when {
                    clamped >= 0.999f -> chapters.size
                    clamped <= 0.001f -> 0
                    else -> (chapters.size * clamped).roundToInt().coerceIn(0, chapters.size)
                }
                val updatedChapters = chapters.mapIndexed { idx, ch ->
                    val safePages = ch.pageCount.coerceAtLeast(1)
                    if (idx < readCount) {
                        ch.copy(
                            isRead = true,
                            currentPage = safePages,
                            updatedAt = now,
                        )
                    } else {
                        ch.copy(
                            isRead = false,
                            currentPage = 0,
                            // Reading resumes at the most recent chapter, so that is the first one left.
                            lastReadAt = if (idx == readCount) now else ch.lastReadAt,
                            updatedAt = now,
                        )
                    }
                }
                chapterDao.upsertChapters(updatedChapters)
            }
        }
    }

    override suspend fun updateWorkRating(workId: String, rating: Float?) {
        val clamped = rating?.coerceIn(0f, 10f)
        workDao.updateRating(
            workId = workId,
            rating = clamped,
            updatedAt = System.currentTimeMillis(),
        )
    }

    override suspend fun updateWorkStatus(workId: String, status: ReadingStatus) {
        workDao.updateStatus(
            workId = workId,
            status = status.name,
            updatedAt = System.currentTimeMillis(),
        )
    }

    override suspend fun addCatalogItemToWishlist(item: CatalogSearchItem, note: String?): Work {
        val now = System.currentTimeMillis()
        val nextOrder = wishlistDao.getMaxWishlistOrder() + 1
        val providerKey = item.provider
            .lowercase(Locale.ROOT)
            .replace(" ", "_")
        val work = Work(
            id = UuidV7.generate(now),
            mediaType = item.mediaType,
            title = item.title,
            sortTitle = item.title,
            authors = item.authors,
            description = item.description,
            tags = item.tags,
            coverRemoteUrl = item.coverUrl,
            status = ReadingStatus.PLAN_TO_READ,
            personalNotes = note?.takeIf { it.isNotBlank() },
            wishlistOrder = nextOrder,
            progressPercent = 0f,
            currentChapterLabel = item.pageOrChapterHint,
            externalSourceLabel = item.provider,
            externalIds = mapOf(providerKey to item.externalId),
            updatedAt = now,
        )
        workDao.upsertWork(work.toEntity())
        return work
    }

    override suspend fun reorderWishlist(orderedWorkIds: List<String>) {
        if (orderedWorkIds.isEmpty()) return
        val now = System.currentTimeMillis()
        database.withTransaction {
            orderedWorkIds.forEachIndexed { index, workId ->
                wishlistDao.updateWishlistOrder(workId = workId, wishlistOrder = index, updatedAt = now)
            }
        }
    }
}
