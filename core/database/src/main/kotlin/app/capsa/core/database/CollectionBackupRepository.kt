package app.capsa.core.database

import androidx.room.withTransaction
import app.capsa.core.model.Annotation
import app.capsa.core.model.Chapter
import app.capsa.core.model.CollectionEntry
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.ReadingSession
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class CapsaPortableBackup(
    val schemaVersion: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val works: List<Work> = emptyList(),
    val sources: List<WorkSource> = emptyList(),
    val chapters: List<Chapter> = emptyList(),
    val annotations: List<Annotation> = emptyList(),
    val collections: List<ReadingCollection> = emptyList(),
    val collectionEntries: List<CollectionEntry> = emptyList(),
    val readingSessions: List<ReadingSession> = emptyList(),
)

interface CollectionBackupRepository {
    fun observeCollections(): Flow<List<ReadingCollection>>
    fun observeAllCollectionEntries(): Flow<List<CollectionEntry>>
    fun observeCollectionEntries(collectionId: String): Flow<List<CollectionEntry>>
    suspend fun upsertCollection(collection: ReadingCollection)
    suspend fun softDeleteCollection(collectionId: String)
    suspend fun upsertCollectionEntry(entry: CollectionEntry)
    suspend fun deleteCollectionEntry(collectionId: String, workId: String)
    suspend fun exportPortableBackupJson(): String
    suspend fun importPortableBackupJson(json: String): Int
}

internal class RoomCollectionBackupRepository(
    private val database: CapsaDatabase,
) : CollectionBackupRepository {
    private val workDao = database.workDao()
    private val sourceDao = database.workSourceDao()
    private val chapterDao = database.chapterDao()
    private val annotationDao = database.annotationDao()
    private val collectionDao = database.collectionDao()
    private val sessionDao = database.readingSessionDao()

    private val prettyBackupJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    override fun observeCollections(): Flow<List<ReadingCollection>> =
        collectionDao.observeCollections().map { entities -> entities.map { it.toDomain() } }

    override fun observeAllCollectionEntries(): Flow<List<CollectionEntry>> =
        collectionDao.observeAllCollectionEntries().map { entities -> entities.map { it.toDomain() } }

    override fun observeCollectionEntries(collectionId: String): Flow<List<CollectionEntry>> =
        collectionDao.observeCollectionEntries(collectionId).map { entities -> entities.map { it.toDomain() } }

    override suspend fun upsertCollection(collection: ReadingCollection) {
        collectionDao.upsertCollection(collection.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    override suspend fun softDeleteCollection(collectionId: String) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            val target = collectionDao.getCollectionById(collectionId)
            collectionDao.reparentChildren(
                oldParentId = collectionId,
                newParentId = target?.parentCollectionId,
                updatedAt = now,
            )
            collectionDao.deleteAllEntriesForCollection(collectionId)
            collectionDao.softDeleteCollection(collectionId, now)
        }
    }

    override suspend fun upsertCollectionEntry(entry: CollectionEntry) {
        collectionDao.upsertCollectionEntry(entry.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    override suspend fun deleteCollectionEntry(collectionId: String, workId: String) {
        collectionDao.deleteCollectionEntry(collectionId, workId)
    }

    override suspend fun exportPortableBackupJson(): String {
        val backup = CapsaPortableBackup(
            schemaVersion = 1,
            exportedAtMs = System.currentTimeMillis(),
            works = workDao.getAllWorksOnce().map { it.toDomain() },
            sources = sourceDao.getAllSourcesOnce().map { it.toDomain() },
            chapters = chapterDao.getAllChaptersOnce().map { it.toDomain() },
            annotations = annotationDao.getAllAnnotationsOnce().map { it.toDomain() },
            collections = collectionDao.getAllCollectionsOnce().map { it.toDomain() },
            collectionEntries = collectionDao.getAllCollectionEntriesOnce().map { it.toDomain() },
            readingSessions = sessionDao.getAllSessionsOnce().map { it.toDomain() },
        )
        return prettyBackupJson.encodeToString(CapsaPortableBackup.serializer(), backup)
    }

    override suspend fun importPortableBackupJson(json: String): Int {
        val backup = CapsaJson.decodeFromString(CapsaPortableBackup.serializer(), json)
        database.withTransaction {
            if (backup.works.isNotEmpty()) {
                workDao.upsertWorks(backup.works.map { it.toEntity() })
            }
            if (backup.sources.isNotEmpty()) {
                sourceDao.upsertSources(backup.sources.map { it.toEntity() })
            }
            if (backup.chapters.isNotEmpty()) {
                chapterDao.upsertChapters(backup.chapters.map { it.toEntity() })
            }
            if (backup.annotations.isNotEmpty()) {
                annotationDao.upsertAnnotations(backup.annotations.map { it.toEntity() })
            }
            if (backup.collections.isNotEmpty()) {
                collectionDao.upsertCollections(backup.collections.map { it.toEntity() })
            }
            if (backup.collectionEntries.isNotEmpty()) {
                collectionDao.upsertCollectionEntries(backup.collectionEntries.map { it.toEntity() })
            }
            if (backup.readingSessions.isNotEmpty()) {
                sessionDao.insertSessions(backup.readingSessions.map { it.toEntity() })
            }
        }
        return backup.works.size
    }
}
