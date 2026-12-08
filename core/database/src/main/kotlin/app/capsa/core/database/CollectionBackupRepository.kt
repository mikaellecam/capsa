package app.capsa.core.database

import androidx.room.withTransaction
import app.capsa.core.model.Annotation
import app.capsa.core.model.Chapter
import app.capsa.core.model.CollectionEntry
import app.capsa.core.model.CollectionKind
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

enum class ShelfOrderKind {
    WORK,
    COLLECTION,
}

data class ShelfOrderItem(
    val id: String,
    val kind: ShelfOrderKind,
)

interface CollectionRepository {
    fun observeCollections(): Flow<List<ReadingCollection>>
    fun observeAllCollectionEntries(): Flow<List<CollectionEntry>>
    fun observeCollectionEntries(collectionId: String): Flow<List<CollectionEntry>>
    suspend fun upsertCollection(collection: ReadingCollection)
    suspend fun softDeleteCollection(collectionId: String)
    suspend fun upsertCollectionEntry(entry: CollectionEntry)
    suspend fun deleteCollectionEntry(collectionId: String, workId: String)
    suspend fun reorderHomeShelf(orderedItems: List<ShelfOrderItem>)
    suspend fun reorderCollectionContents(collectionId: String, orderedItems: List<ShelfOrderItem>)
    suspend fun moveWorkToCollection(
        workId: String,
        targetCollectionId: String,
        removeFromCollectionId: String? = null,
    )
    suspend fun moveWorkOutOfCollection(
        workId: String,
        fromCollectionId: String,
        parentCollectionId: String?,
    )
    suspend fun reparentCollection(collectionId: String, newParentId: String?)
    suspend fun createCollectionWithItems(
        name: String,
        description: String?,
        parentCollectionId: String?,
        workIds: List<String>,
        childCollectionIds: List<String>,
        removeFromCollectionId: String? = null,
    ): ReadingCollection
}

interface PortableBackupRepository {
    suspend fun exportPortableBackupJson(): String
    suspend fun importPortableBackupJson(json: String): Int
}

interface CollectionBackupRepository : CollectionRepository, PortableBackupRepository

internal class RoomCollectionBackupRepository(
    private val database: CapsaDatabase,
) : CollectionBackupRepository {
    private val workDao = database.workDao()
    private val sourceDao = database.workSourceDao()
    private val chapterDao = database.chapterDao()
    private val annotationDao = database.annotationDao()
    private val collectionDao = database.collectionDao()
    private val collectionEntryDao = database.collectionEntryDao()
    private val sessionDao = database.readingSessionDao()

    private val prettyBackupJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    override fun observeCollections(): Flow<List<ReadingCollection>> =
        collectionDao.observeCollections().map { entities -> entities.map { it.toDomain() } }

    override fun observeAllCollectionEntries(): Flow<List<CollectionEntry>> =
        collectionEntryDao.observeAllCollectionEntries().map { entities -> entities.map { it.toDomain() } }

    override fun observeCollectionEntries(collectionId: String): Flow<List<CollectionEntry>> =
        collectionEntryDao.observeCollectionEntries(collectionId).map { entities -> entities.map { it.toDomain() } }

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
            collectionEntryDao.deleteAllEntriesForCollection(collectionId)
            collectionDao.softDeleteCollection(collectionId, now)
        }
    }

    override suspend fun upsertCollectionEntry(entry: CollectionEntry) {
        collectionEntryDao.upsertCollectionEntry(entry.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    override suspend fun deleteCollectionEntry(collectionId: String, workId: String) {
        collectionEntryDao.deleteCollectionEntry(collectionId, workId)
    }

    override suspend fun reorderHomeShelf(orderedItems: List<ShelfOrderItem>) {
        if (orderedItems.isEmpty()) return
        val now = System.currentTimeMillis()
        database.withTransaction {
            orderedItems.forEachIndexed { index, item ->
                when (item.kind) {
                    ShelfOrderKind.WORK -> workDao.updateLibraryOrder(
                        workId = item.id,
                        libraryOrder = index,
                        updatedAt = now,
                    )
                    ShelfOrderKind.COLLECTION -> collectionDao.updateCollectionSortOrder(
                        collectionId = item.id,
                        sortOrder = index,
                        updatedAt = now,
                    )
                }
            }
        }
    }

    override suspend fun reorderCollectionContents(
        collectionId: String,
        orderedItems: List<ShelfOrderItem>,
    ) {
        if (orderedItems.isEmpty()) return
        val now = System.currentTimeMillis()
        database.withTransaction {
            orderedItems.forEachIndexed { index, item ->
                when (item.kind) {
                    ShelfOrderKind.WORK -> collectionEntryDao.updateCollectionEntryRank(
                        collectionId = collectionId,
                        workId = item.id,
                        rankPosition = index,
                        updatedAt = now,
                    )
                    ShelfOrderKind.COLLECTION -> collectionDao.updateCollectionSortOrder(
                        collectionId = item.id,
                        sortOrder = index,
                        updatedAt = now,
                    )
                }
            }
        }
    }

    override suspend fun moveWorkToCollection(
        workId: String,
        targetCollectionId: String,
        removeFromCollectionId: String?,
    ) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            if (removeFromCollectionId != null && removeFromCollectionId != targetCollectionId) {
                collectionEntryDao.deleteCollectionEntry(removeFromCollectionId, workId)
            }
            val existingCount = collectionEntryDao.getAllCollectionEntriesOnce()
                .count { it.collectionId == targetCollectionId }
            collectionEntryDao.upsertCollectionEntry(
                CollectionEntry(
                    collectionId = targetCollectionId,
                    workId = workId,
                    rankPosition = existingCount,
                    updatedAt = now,
                ).toEntity(),
            )
        }
    }

    override suspend fun moveWorkOutOfCollection(
        workId: String,
        fromCollectionId: String,
        parentCollectionId: String?,
    ) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            collectionEntryDao.deleteCollectionEntry(fromCollectionId, workId)
            if (parentCollectionId != null) {
                val existingCount = collectionEntryDao.getAllCollectionEntriesOnce()
                    .count { it.collectionId == parentCollectionId }
                collectionEntryDao.upsertCollectionEntry(
                    CollectionEntry(
                        collectionId = parentCollectionId,
                        workId = workId,
                        rankPosition = existingCount,
                        updatedAt = now,
                    ).toEntity(),
                )
            }
        }
    }

    override suspend fun reparentCollection(collectionId: String, newParentId: String?) {
        if (collectionId == newParentId) return
        val now = System.currentTimeMillis()
        collectionDao.updateCollectionParent(
            collectionId = collectionId,
            parentCollectionId = newParentId,
            sortOrder = null,
            updatedAt = now,
        )
    }

    override suspend fun createCollectionWithItems(
        name: String,
        description: String?,
        parentCollectionId: String?,
        workIds: List<String>,
        childCollectionIds: List<String>,
        removeFromCollectionId: String?,
    ): ReadingCollection {
        val now = System.currentTimeMillis()
        val created = ReadingCollection(
            name = name.trim(),
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            kind = CollectionKind.SHELF,
            parentCollectionId = parentCollectionId,
            updatedAt = now,
        )
        database.withTransaction {
            collectionDao.upsertCollection(created.toEntity())
            workIds.distinct().forEachIndexed { index, workId ->
                if (removeFromCollectionId != null) {
                    collectionEntryDao.deleteCollectionEntry(removeFromCollectionId, workId)
                }
                collectionEntryDao.upsertCollectionEntry(
                    CollectionEntry(
                        collectionId = created.id,
                        workId = workId,
                        rankPosition = index,
                        updatedAt = now,
                    ).toEntity(),
                )
            }
            childCollectionIds.distinct().forEachIndexed { index, childId ->
                if (childId != created.id) {
                    collectionDao.updateCollectionParent(
                        collectionId = childId,
                        parentCollectionId = created.id,
                        sortOrder = index,
                        updatedAt = now,
                    )
                }
            }
        }
        return created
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
            collectionEntries = collectionEntryDao.getAllCollectionEntriesOnce().map { it.toDomain() },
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
                collectionEntryDao.upsertCollectionEntries(backup.collectionEntries.map { it.toEntity() })
            }
            if (backup.readingSessions.isNotEmpty()) {
                sessionDao.insertSessions(backup.readingSessions.map { it.toEntity() })
            }
        }
        return backup.works.size
    }
}
