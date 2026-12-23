package app.capsa.core.database

import app.capsa.core.model.WorkSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

interface StoredFileRepository {
    /** Works with a file on the device. They belong in the library even while planned. */
    fun observeWorkIdsWithFile(): Flow<Set<String>>

    /** Sources with a stored file whose work is still in the library. */
    suspend fun getLiveFileSources(): List<WorkSource>

    /** Book and cover files in use. */
    suspend fun getLiveFilePaths(): List<String>

    /** Book and cover files that belong to a removed source or work. */
    suspend fun getRemovedFilePaths(): List<String>
}

internal class RoomStoredFileRepository(
    database: CapsaDatabase,
) : StoredFileRepository {
    private val sourceDao = database.workSourceDao()

    override fun observeWorkIdsWithFile(): Flow<Set<String>> =
        sourceDao.observeWorkIdsWithFile().map { it.toSet() }.distinctUntilChanged()

    override suspend fun getLiveFileSources(): List<WorkSource> =
        sourceDao.getLiveFileSources().map { it.toDomain() }

    override suspend fun getLiveFilePaths(): List<String> = sourceDao.getLiveFilePaths()

    override suspend fun getRemovedFilePaths(): List<String> = sourceDao.getRemovedFilePaths()
}
