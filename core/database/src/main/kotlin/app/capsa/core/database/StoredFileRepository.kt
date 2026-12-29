package app.capsa.core.database

import androidx.room.withTransaction
import app.capsa.core.model.Chapter
import app.capsa.core.model.WorkSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Chapter 1 is left out: it is also what a comic without any number gets. */
internal fun volumeLabel(volume: Float?, number: Float?): String? = listOfNotNull(
    volume?.let { "Vol. ${it.toString().removeSuffix(".0")}" },
    number?.takeIf { it != 1f }?.let { "Ch. ${it.toString().removeSuffix(".0")}" },
).joinToString(" · ").ifEmpty { null }

interface StoredFileRepository {
    /** Works with a file on the device or on a Capsa Server. They belong in the library even while planned. */
    fun observeWorkIdsWithFile(): Flow<Set<String>>

    /** Work id to "Vol. 2" or "Ch. 14", for comics that would otherwise all show the same series title. */
    fun observeVolumeLabels(): Flow<Map<String, String>>

    /** Sources with a stored file whose work is still in the library. Cached web chapters are not stored files. */
    suspend fun getLiveFileSources(): List<WorkSource>

    /** Records the hash of a source that has none yet. */
    suspend fun setMissingContentHash(sourceId: String, contentHash: String)

    /** The website sources of every followed series. */
    suspend fun getLiveWebSources(): List<WorkSource>

    /** Book and cover files in use. */
    suspend fun getLiveFilePaths(): List<String>

    /** Book and cover files that belong to a removed source or work. */
    suspend fun getRemovedFilePaths(): List<String>

    /** Saves [changed], the first of which now has the pages of the part [removedId], and removes that one. */
    suspend fun joinParts(changed: List<Chapter>, removedId: String)
}

internal class RoomStoredFileRepository(
    private val database: CapsaDatabase,
) : StoredFileRepository {
    private val sourceDao = database.workSourceDao()
    private val chapterDao = database.chapterDao()

    override fun observeWorkIdsWithFile(): Flow<Set<String>> =
        sourceDao.observeWorkIdsWithFile().map { it.toSet() }.distinctUntilChanged()

    override fun observeVolumeLabels(): Flow<Map<String, String>> =
        chapterDao.observeSeriesPositions().map { rows ->
            rows.mapNotNull { row -> volumeLabel(row.volume, row.number)?.let { row.workId to it } }.toMap()
        }.distinctUntilChanged()

    override suspend fun getLiveFileSources(): List<WorkSource> =
        sourceDao.getLiveFileSources().map { it.toDomain() }

    override suspend fun setMissingContentHash(sourceId: String, contentHash: String) =
        sourceDao.setMissingContentHash(sourceId, contentHash)

    override suspend fun getLiveWebSources(): List<WorkSource> =
        sourceDao.getLiveWebSources().map { it.toDomain() }

    override suspend fun getLiveFilePaths(): List<String> = sourceDao.getLiveFilePaths()

    override suspend fun getRemovedFilePaths(): List<String> = sourceDao.getRemovedFilePaths()

    override suspend fun joinParts(changed: List<Chapter>, removedId: String) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            chapterDao.upsertChapters(changed.map { it.copy(updatedAt = now).toEntity() })
            chapterDao.softDeleteChapter(removedId, now)
        }
    }
}
