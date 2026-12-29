package app.capsa.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkDao {
    @Query(
        """
        SELECT * FROM works
        WHERE deletedAt IS NULL AND (
            status != 'PLAN_TO_READ' OR id IN (
                SELECT workId FROM work_sources
                WHERE (localCachePath IS NOT NULL OR sourceType = 'CAPSA_SERVER') AND deletedAt IS NULL
            )
        )
        ORDER BY COALESCE(lastReadAt, updatedAt) DESC
        """,
    )
    fun observeLibraryWorks(): Flow<List<WorkEntity>>

    @Query(
        """
        SELECT * FROM works
        WHERE deletedAt IS NULL
        ORDER BY COALESCE(lastReadAt, updatedAt) DESC
        """,
    )
    fun observeAllWorks(): Flow<List<WorkEntity>>

    @Query("SELECT * FROM works WHERE id = :workId AND deletedAt IS NULL LIMIT 1")
    fun observeWork(workId: String): Flow<WorkEntity?>

    @Query("SELECT * FROM works WHERE id = :workId AND deletedAt IS NULL LIMIT 1")
    suspend fun getWorkById(workId: String): WorkEntity?

    @Query("SELECT * FROM works")
    suspend fun getAllWorksIncludingDeleted(): List<WorkEntity>

    @Query("SELECT * FROM works WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    suspend fun getAllWorksOnce(): List<WorkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWork(work: WorkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorks(works: List<WorkEntity>)

    @Query(
        """
        UPDATE works
        SET readingRound = readingRound + (:startsRound AND :progressPercent < progressPercent),
            progressPercent = :progressPercent,
            currentChapterLabel = COALESCE(:chapterLabel, currentChapterLabel),
            startedAt = COALESCE(startedAt, :nowMs),
            lastReadAt = :nowMs,
            updatedAt = :nowMs
        WHERE id = :workId
        """,
    )
    suspend fun updateProgress(
        workId: String,
        progressPercent: Float,
        chapterLabel: String?,
        nowMs: Long,
        startsRound: Boolean = false,
    )

    @Query(
        """
        UPDATE works
        SET status = 'READING', startedAt = COALESCE(startedAt, :nowMs), updatedAt = :nowMs
        WHERE id = :workId AND status IN ('PLAN_TO_READ', 'UNTRACKED')
        """,
    )
    suspend fun markStarted(workId: String, nowMs: Long)

    @Query("UPDATE works SET personalRating = :rating, updatedAt = :updatedAt WHERE id = :workId")
    suspend fun updateRating(workId: String, rating: Float?, updatedAt: Long)

    @Query(
        """
        UPDATE works
        SET status = :status,
            startedAt = CASE WHEN :status = 'READING' AND startedAt IS NULL THEN :updatedAt ELSE startedAt END,
            finishedAt = CASE WHEN :status = 'COMPLETED' THEN COALESCE(finishedAt, :updatedAt) ELSE finishedAt END,
            updatedAt = :updatedAt
        WHERE id = :workId
        """,
    )
    suspend fun updateStatus(workId: String, status: String, updatedAt: Long)

    @Query("UPDATE works SET libraryOrder = :libraryOrder, updatedAt = :updatedAt WHERE id = :workId")
    suspend fun updateLibraryOrder(workId: String, libraryOrder: Int, updatedAt: Long)

    @Query("UPDATE works SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :workId")
    suspend fun softDeleteWork(workId: String, deletedAt: Long)
}

@Dao
interface WishlistDao {
    @Query(
        """
        SELECT * FROM works
        WHERE deletedAt IS NULL AND status = 'PLAN_TO_READ'
        ORDER BY COALESCE(wishlistOrder, 2147483647) ASC, updatedAt DESC
        """,
    )
    fun observeWishlistWorks(): Flow<List<WorkEntity>>

    @Query("SELECT COALESCE(MAX(wishlistOrder), -1) FROM works WHERE deletedAt IS NULL AND status = 'PLAN_TO_READ'")
    suspend fun getMaxWishlistOrder(): Int

    @Query("UPDATE works SET wishlistOrder = :wishlistOrder, updatedAt = :updatedAt WHERE id = :workId")
    suspend fun updateWishlistOrder(workId: String, wishlistOrder: Int, updatedAt: Long)
}

@Dao
interface WorkSourceDao {
    @Query(
        """
        SELECT DISTINCT workId FROM work_sources
        WHERE (localCachePath IS NOT NULL OR sourceType = 'CAPSA_SERVER') AND deletedAt IS NULL
        """,
    )
    fun observeWorkIdsWithFile(): Flow<List<String>>

    @Query("SELECT * FROM work_sources WHERE workId = :workId AND deletedAt IS NULL ORDER BY updatedAt DESC")
    fun observeSourcesForWork(workId: String): Flow<List<WorkSourceEntity>>

    @Query("SELECT * FROM work_sources WHERE workId = :workId AND deletedAt IS NULL ORDER BY updatedAt DESC")
    suspend fun getSourcesForWorkOnce(workId: String): List<WorkSourceEntity>

    @Query(
        """
        SELECT s.* FROM work_sources s
        JOIN works w ON w.id = s.workId
        WHERE s.localCachePath IS NOT NULL AND s.sourceType != 'WEB' AND s.deletedAt IS NULL AND w.deletedAt IS NULL
        """,
    )
    suspend fun getLiveFileSources(): List<WorkSourceEntity>

    @Query(
        """
        SELECT s.* FROM work_sources s
        JOIN works w ON w.id = s.workId
        WHERE s.sourceType = 'WEB' AND s.deletedAt IS NULL AND w.deletedAt IS NULL
        """,
    )
    suspend fun getLiveWebSources(): List<WorkSourceEntity>

    @Query(
        """
        SELECT s.localCachePath FROM work_sources s
        JOIN works w ON w.id = s.workId
        WHERE s.localCachePath IS NOT NULL AND s.deletedAt IS NULL AND w.deletedAt IS NULL
        UNION
        SELECT coverLocalPath FROM works WHERE coverLocalPath IS NOT NULL AND deletedAt IS NULL
        """,
    )
    suspend fun getLiveFilePaths(): List<String>

    @Query(
        """
        SELECT s.localCachePath FROM work_sources s
        JOIN works w ON w.id = s.workId
        WHERE s.localCachePath IS NOT NULL AND (s.deletedAt IS NOT NULL OR w.deletedAt IS NOT NULL)
        UNION
        SELECT coverLocalPath FROM works WHERE coverLocalPath IS NOT NULL AND deletedAt IS NOT NULL
        """,
    )
    suspend fun getRemovedFilePaths(): List<String>

    /** Titles with a file that came from this device, which may be the only copy. */
    @Query(
        """
        SELECT DISTINCT workId FROM work_sources
        WHERE localCachePath IS NOT NULL AND sourceType != 'CAPSA_SERVER' AND deletedAt IS NULL
        """,
    )
    suspend fun getWorkIdsWithOwnFile(): List<String>

    /** Leaves `updatedAt` alone: the hash is not an edit, and the preferred source is the one updated last. */
    @Query("UPDATE work_sources SET contentHash = :contentHash WHERE id = :sourceId AND contentHash IS NULL")
    suspend fun setMissingContentHash(sourceId: String, contentHash: String)

    @Query("SELECT * FROM work_sources")
    suspend fun getAllSourcesIncludingDeleted(): List<WorkSourceEntity>

    @Query("SELECT * FROM work_sources WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    suspend fun getAllSourcesOnce(): List<WorkSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSource(source: WorkSourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSources(sources: List<WorkSourceEntity>)

    @Query("UPDATE work_sources SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :sourceId")
    suspend fun softDeleteSource(sourceId: String, deletedAt: Long)
}

/** Where a single-file comic sits in its series. */
data class SeriesPositionRow(val workId: String, val volume: Float?, val number: Float?)

@Dao
interface ChapterDao {
    @Query(
        """
        SELECT c.workId AS workId, MAX(c.volume) AS volume, MAX(c.number) AS number FROM chapters c
        JOIN works w ON w.id = c.workId
        WHERE w.mediaType != 'BOOK' AND c.deletedAt IS NULL
        GROUP BY c.workId HAVING COUNT(*) = 1
        """,
    )
    fun observeSeriesPositions(): Flow<List<SeriesPositionRow>>

    @Query(
        """
        SELECT * FROM chapters
        WHERE workId = :workId AND deletedAt IS NULL
        ORDER BY COALESCE(volume, 0) ASC, COALESCE(number, 0) ASC, title ASC
        """,
    )
    fun observeChaptersForWork(workId: String): Flow<List<ChapterEntity>>

    @Query(
        """
        SELECT * FROM chapters
        WHERE workId = :workId AND deletedAt IS NULL
        ORDER BY COALESCE(volume, 0) ASC, COALESCE(number, 0) ASC, title ASC
        """,
    )
    suspend fun getChaptersForWorkOnce(workId: String): List<ChapterEntity>

    @Query("SELECT * FROM chapters")
    suspend fun getAllChaptersIncludingDeleted(): List<ChapterEntity>

    @Query(
        """
        SELECT * FROM chapters
        WHERE deletedAt IS NULL
        ORDER BY workId ASC, COALESCE(volume, 0) ASC, COALESCE(number, 0) ASC
        """,
    )
    suspend fun getAllChaptersOnce(): List<ChapterEntity>

    @Query("UPDATE chapters SET deletedAt = :nowMs, updatedAt = :nowMs WHERE id = :chapterId")
    suspend fun softDeleteChapter(chapterId: String, nowMs: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChapter(chapter: ChapterEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChapters(chapters: List<ChapterEntity>)

    @Query(
        """
        UPDATE chapters
        SET currentPage = :currentPage,
            isRead = :isRead,
            progressLocator = COALESCE(:progressLocator, progressLocator),
            lastReadAt = :nowMs,
            updatedAt = :nowMs
        WHERE id = :chapterId
        """,
    )
    suspend fun updateChapterProgress(
        chapterId: String,
        currentPage: Int,
        isRead: Boolean,
        progressLocator: String?,
        nowMs: Long,
    )

    @Query("DELETE FROM chapters WHERE workId = :workId")
    suspend fun deleteChaptersForWork(workId: String)
}

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations WHERE workId = :workId AND deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeAnnotationsForWork(workId: String): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeAllAnnotations(): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations")
    suspend fun getAllAnnotationsIncludingDeleted(): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    suspend fun getAllAnnotationsOnce(): List<AnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnnotation(annotation: AnnotationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnnotations(annotations: List<AnnotationEntity>)

    @Query("UPDATE annotations SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :annotationId")
    suspend fun softDeleteAnnotation(annotationId: String, deletedAt: Long)
}

@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections")
    suspend fun getAllCollectionsIncludingDeleted(): List<CollectionEntity>

    @Query("SELECT * FROM collections WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    suspend fun getAllCollectionsOnce(): List<CollectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollection(collection: CollectionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollections(collections: List<CollectionEntity>)

    @Query("UPDATE collections SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :collectionId")
    suspend fun softDeleteCollection(collectionId: String, deletedAt: Long)

    @Query("SELECT * FROM collections WHERE id = :collectionId AND deletedAt IS NULL LIMIT 1")
    suspend fun getCollectionById(collectionId: String): CollectionEntity?

    @Query(
        """
        UPDATE collections
        SET parentCollectionId = :newParentId, updatedAt = :updatedAt
        WHERE parentCollectionId = :oldParentId AND deletedAt IS NULL
        """,
    )
    suspend fun reparentChildren(oldParentId: String, newParentId: String?, updatedAt: Long)

    @Query(
        """
        UPDATE collections
        SET sortOrder = :sortOrder, updatedAt = :updatedAt
        WHERE id = :collectionId AND deletedAt IS NULL
        """,
    )
    suspend fun updateCollectionSortOrder(collectionId: String, sortOrder: Int, updatedAt: Long)

    @Query(
        """
        UPDATE collections
        SET parentCollectionId = :parentCollectionId, sortOrder = :sortOrder, updatedAt = :updatedAt
        WHERE id = :collectionId AND deletedAt IS NULL
        """,
    )
    suspend fun updateCollectionParent(
        collectionId: String,
        parentCollectionId: String?,
        sortOrder: Int?,
        updatedAt: Long,
    )
}

@Dao
interface CollectionEntryDao {
    @Query("SELECT * FROM collection_entries ORDER BY collectionId ASC, rankPosition ASC")
    fun observeAllCollectionEntries(): Flow<List<CollectionEntryEntity>>

    @Query("SELECT * FROM collection_entries WHERE collectionId = :collectionId ORDER BY rankPosition ASC")
    fun observeCollectionEntries(collectionId: String): Flow<List<CollectionEntryEntity>>

    @Query("SELECT * FROM collection_entries ORDER BY collectionId ASC, rankPosition ASC")
    suspend fun getAllCollectionEntriesOnce(): List<CollectionEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollectionEntry(entry: CollectionEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollectionEntries(entries: List<CollectionEntryEntity>)

    @Query(
        """
        UPDATE collection_entries
        SET rankPosition = :rankPosition, updatedAt = :updatedAt
        WHERE collectionId = :collectionId AND workId = :workId
        """,
    )
    suspend fun updateCollectionEntryRank(
        collectionId: String,
        workId: String,
        rankPosition: Int,
        updatedAt: Long,
    )

    @Query("DELETE FROM collection_entries WHERE collectionId = :collectionId AND workId = :workId")
    suspend fun deleteCollectionEntry(collectionId: String, workId: String)

    @Query("DELETE FROM collection_entries WHERE collectionId = :collectionId")
    suspend fun deleteAllEntriesForCollection(collectionId: String)
}

@Dao
interface ReadingSessionDao {
    @Query("SELECT * FROM reading_sessions ORDER BY startedAt DESC")
    fun observeReadingSessions(): Flow<List<ReadingSessionEntity>>

    @Query("SELECT * FROM reading_sessions WHERE workId = :workId ORDER BY startedAt DESC")
    fun observeSessionsForWork(workId: String): Flow<List<ReadingSessionEntity>>

    @Query("SELECT * FROM reading_sessions ORDER BY startedAt DESC")
    suspend fun getAllSessionsOnce(): List<ReadingSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ReadingSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(sessions: List<ReadingSessionEntity>)

    @Query("DELETE FROM reading_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)
}
