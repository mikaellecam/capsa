package app.capsa.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** What this device and the server last agreed on, for one group of one record. Only those with a row are synced. */
@Entity(tableName = "sync_shadow", primaryKeys = ["kind", "recordId", "groupName"])
data class SyncShadowEntity(
    val kind: String,
    val recordId: String,
    val groupName: String,
    /** JSON, as read back from this database. */
    val value: String,
    val rev: Long,
    /** Changed during a sync: it is sent even if it was changed back since. */
    val mustSend: Boolean,
)

/** A single row. The shadow belongs to one account on one server. */
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val id: Int = 0,
    val accountName: String,
    val epoch: String?,
    val cursor: Long,
)

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_state LIMIT 1")
    suspend fun getState(): SyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(state: SyncStateEntity)

    @Query("SELECT * FROM sync_shadow")
    suspend fun getShadow(): List<SyncShadowEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShadow(rows: List<SyncShadowEntity>)

    @Query("DELETE FROM sync_shadow WHERE kind = :kind AND recordId = :recordId")
    suspend fun forget(kind: String, recordId: String)

    @Query("DELETE FROM sync_shadow")
    suspend fun forgetAll()

    @Query("UPDATE sync_shadow SET rev = 0, mustSend = 1")
    suspend fun sendEverythingAgain()

    @Query("SELECT * FROM works WHERE id IN (SELECT recordId FROM sync_shadow WHERE kind = 'work')")
    suspend fun getSyncedWorks(): List<WorkEntity>

    @Query("SELECT * FROM work_sources WHERE id IN (SELECT recordId FROM sync_shadow WHERE kind = 'source')")
    suspend fun getSyncedSources(): List<WorkSourceEntity>

    @Query("SELECT * FROM chapters WHERE id IN (SELECT recordId FROM sync_shadow WHERE kind = 'chapter')")
    suspend fun getSyncedChapters(): List<ChapterEntity>

    @Query("SELECT * FROM works WHERE id IN (:ids)")
    suspend fun getWorks(ids: List<String>): List<WorkEntity>

    @Query("SELECT * FROM work_sources WHERE id IN (:ids)")
    suspend fun getSources(ids: List<String>): List<WorkSourceEntity>

    @Query("SELECT * FROM chapters WHERE id IN (:ids)")
    suspend fun getChapters(ids: List<String>): List<ChapterEntity>
}

/** The copies of a server's files and covers on this device. */
@Dao
interface ServerCopyDao {
    /** Titles with a file that came from this device, which may be the only copy. */
    @Query(
        """
        SELECT DISTINCT workId FROM work_sources
        WHERE localCachePath IS NOT NULL AND sourceType != 'CAPSA_SERVER' AND deletedAt IS NULL
        """,
    )
    suspend fun getWorkIdsWithOwnFile(): List<String>

    /** What is on this device is no business of the server's, so `updatedAt` stays. */
    @Query(
        """
        UPDATE work_sources SET localCachePath = :path, securityStatus = :status, securitySummary = :summary
        WHERE id = :sourceId
        """,
    )
    suspend fun setKeptFile(sourceId: String, path: String?, status: String, summary: String?)

    /** Not an edit, so `updatedAt` stays. */
    @Query("UPDATE works SET coverLocalPath = :path WHERE id = :workId")
    suspend fun setCover(workId: String, path: String)
}
