package app.capsa.core.database

import app.capsa.core.model.WorkSource

interface StoredFileRepository {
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

    override suspend fun getLiveFileSources(): List<WorkSource> =
        sourceDao.getLiveFileSources().map { it.toDomain() }

    override suspend fun getLiveFilePaths(): List<String> = sourceDao.getLiveFilePaths()

    override suspend fun getRemovedFilePaths(): List<String> = sourceDao.getRemovedFilePaths()
}
