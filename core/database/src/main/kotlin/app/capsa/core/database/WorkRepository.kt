package app.capsa.core.database

import androidx.room.withTransaction
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.UuidV7
import app.capsa.core.model.Work
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale

interface WorkRepository {
    fun observeLibraryWorks(): Flow<List<Work>>
    fun observeWishlistWorks(): Flow<List<Work>>
    fun observeAllWorks(): Flow<List<Work>>
    fun observeWork(workId: String): Flow<Work?>
    suspend fun getWork(workId: String): Work?
    suspend fun upsertWork(work: Work)
    suspend fun softDeleteWork(workId: String)
    suspend fun updateWorkProgress(workId: String, progressPercent: Float, chapterLabel: String?)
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

    override fun observeLibraryWorks(): Flow<List<Work>> =
        workDao.observeLibraryWorks().map { entities -> entities.map { it.toDomain() } }

    override fun observeWishlistWorks(): Flow<List<Work>> =
        wishlistDao.observeWishlistWorks().map { entities -> entities.map { it.toDomain() } }

    override fun observeAllWorks(): Flow<List<Work>> =
        workDao.observeAllWorks().map { entities -> entities.map { it.toDomain() } }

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
