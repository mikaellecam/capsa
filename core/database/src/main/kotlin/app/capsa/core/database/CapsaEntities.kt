package app.capsa.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "works",
    indices = [
        Index("status"),
        Index("deletedAt"),
        Index("wishlistOrder"),
        Index("lastReadAt"),
    ],
)
data class WorkEntity(
    @PrimaryKey val id: String,
    val mediaType: String,
    val title: String,
    val sortTitle: String,
    val originalTitle: String?,
    val authorsJson: String,
    val description: String?,
    val tagsJson: String,
    val coverLocalPath: String?,
    val coverRemoteUrl: String?,
    val status: String,
    val personalRating: Float?,
    val personalNotes: String?,
    val wishlistOrder: Int?,
    val libraryOrder: Int? = null,
    val progressPercent: Float,
    val currentChapterLabel: String?,
    val externalSourceLabel: String?,
    val externalIdsJson: String,
    val startedAt: Long?,
    val finishedAt: Long?,
    val lastReadAt: Long?,
    val updatedAt: Long,
    val deletedAt: Long?,
    @ColumnInfo(defaultValue = "0") val readingRound: Int = 0,
)

@Entity(
    tableName = "work_sources",
    indices = [
        Index("workId"),
        Index("deletedAt"),
    ],
)
data class WorkSourceEntity(
    @PrimaryKey val id: String,
    val workId: String,
    val sourceType: String,
    val displayName: String,
    val uriOrRemoteId: String,
    val format: String,
    val localCachePath: String?,
    val contentHash: String?,
    val securityStatus: String,
    val securitySummary: String?,
    val updatedAt: Long,
    val deletedAt: Long?,
)

@Entity(
    tableName = "chapters",
    indices = [
        Index("workId"),
        Index("sourceId"),
    ],
)
data class ChapterEntity(
    @PrimaryKey val id: String,
    val workId: String,
    val sourceId: String,
    val number: Float?,
    val volume: Float?,
    val title: String,
    val isRead: Boolean,
    val isDownloaded: Boolean,
    @ColumnInfo(defaultValue = "0") val firstPage: Int,
    val pageCount: Int,
    val currentPage: Int,
    val progressLocator: String?,
    val lastReadAt: Long?,
    val updatedAt: Long,
    val deletedAt: Long?,
)

@Entity(
    tableName = "annotations",
    indices = [
        Index("workId"),
        Index("chapterId"),
        Index("deletedAt"),
    ],
)
data class AnnotationEntity(
    @PrimaryKey val id: String,
    val workId: String,
    val chapterId: String?,
    val type: String,
    val locatorJson: String,
    val quoteText: String?,
    val noteText: String?,
    val colorHex: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
)

@Entity(
    tableName = "collections",
    indices = [
        Index("deletedAt"),
        Index("parentCollectionId"),
    ],
)
data class CollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String?,
    val kind: String,
    val parentCollectionId: String? = null,
    val sortOrder: Int? = null,
    val updatedAt: Long,
    val deletedAt: Long?,
)

@Entity(
    tableName = "collection_entries",
    primaryKeys = ["collectionId", "workId"],
    indices = [
        Index("collectionId"),
        Index("workId"),
    ],
)
data class CollectionEntryEntity(
    val collectionId: String,
    val workId: String,
    val rankPosition: Int,
    val tierLabel: String?,
    val updatedAt: Long,
)

@Entity(
    tableName = "reading_sessions",
    indices = [
        Index("workId"),
        Index("startedAt"),
    ],
)
data class ReadingSessionEntity(
    @PrimaryKey val id: String,
    val workId: String,
    val mediaType: String,
    val startedAt: Long,
    val endedAt: Long,
    val durationSeconds: Long,
    val pagesOrPercentDelta: Float,
    val deviceId: String,
)
