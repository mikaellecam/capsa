package app.capsa.core.database

import app.capsa.core.model.Annotation
import app.capsa.core.model.AnnotationType
import app.capsa.core.model.Chapter
import app.capsa.core.model.CollectionEntry
import app.capsa.core.model.CollectionKind
import app.capsa.core.model.FileFormat
import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.ReadingSession
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.SourceType
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

internal val CapsaJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private val stringListSerializer = ListSerializer(String.serializer())
private val stringMapSerializer = MapSerializer(String.serializer(), String.serializer())

private fun encodeStringList(values: List<String>): String =
    CapsaJson.encodeToString(stringListSerializer, values)

private fun decodeStringList(raw: String): List<String> =
    runCatching { CapsaJson.decodeFromString(stringListSerializer, raw) }.getOrDefault(emptyList())

private fun encodeStringMap(values: Map<String, String>): String =
    CapsaJson.encodeToString(stringMapSerializer, values)

private fun decodeStringMap(raw: String): Map<String, String> =
    runCatching { CapsaJson.decodeFromString(stringMapSerializer, raw) }.getOrDefault(emptyMap())

private inline fun <reified T : Enum<T>> parseEnumOrDefault(raw: String, default: T): T =
    runCatching { enumValueOf<T>(raw) }.getOrDefault(default)

/** Converts query results off the collector's thread, which is the UI thread for every screen. */
internal fun <E, D> Flow<List<E>>.mapRows(toDomain: (E) -> D): Flow<List<D>> =
    map { rows -> rows.map(toDomain) }.flowOn(Dispatchers.Default)

fun WorkEntity.toDomain(): Work = Work(
    id = id,
    mediaType = parseEnumOrDefault(mediaType, MediaType.BOOK),
    title = title,
    sortTitle = sortTitle,
    originalTitle = originalTitle,
    authors = decodeStringList(authorsJson),
    description = description,
    tags = decodeStringList(tagsJson),
    coverLocalPath = coverLocalPath,
    coverRemoteUrl = coverRemoteUrl,
    status = parseEnumOrDefault(status, ReadingStatus.READING),
    personalRating = personalRating,
    personalNotes = personalNotes,
    wishlistOrder = wishlistOrder,
    libraryOrder = libraryOrder,
    progressPercent = progressPercent,
    currentChapterLabel = currentChapterLabel,
    externalSourceLabel = externalSourceLabel,
    externalIds = decodeStringMap(externalIdsJson),
    startedAt = startedAt,
    finishedAt = finishedAt,
    lastReadAt = lastReadAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    readingRound = readingRound,
)

fun Work.toEntity(): WorkEntity = WorkEntity(
    id = id,
    mediaType = mediaType.name,
    title = title,
    sortTitle = sortTitle,
    originalTitle = originalTitle,
    authorsJson = encodeStringList(authors),
    description = description,
    tagsJson = encodeStringList(tags),
    coverLocalPath = coverLocalPath,
    coverRemoteUrl = coverRemoteUrl,
    status = status.name,
    personalRating = personalRating,
    personalNotes = personalNotes,
    wishlistOrder = wishlistOrder,
    libraryOrder = libraryOrder,
    progressPercent = progressPercent,
    currentChapterLabel = currentChapterLabel,
    externalSourceLabel = externalSourceLabel,
    externalIdsJson = encodeStringMap(externalIds),
    startedAt = startedAt,
    finishedAt = finishedAt,
    lastReadAt = lastReadAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    readingRound = readingRound,
)

fun WorkSourceEntity.toDomain(): WorkSource = WorkSource(
    id = id,
    workId = workId,
    sourceType = parseEnumOrDefault(sourceType, SourceType.LOCAL_FILE),
    displayName = displayName,
    uriOrRemoteId = uriOrRemoteId,
    format = parseEnumOrDefault(format, FileFormat.EPUB),
    localCachePath = localCachePath,
    contentHash = contentHash,
    securityStatus = parseEnumOrDefault(securityStatus, SecurityStatus.UNVERIFIED),
    securitySummary = securitySummary,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun WorkSource.toEntity(): WorkSourceEntity = WorkSourceEntity(
    id = id,
    workId = workId,
    sourceType = sourceType.name,
    displayName = displayName,
    uriOrRemoteId = uriOrRemoteId,
    format = format.name,
    localCachePath = localCachePath,
    contentHash = contentHash,
    securityStatus = securityStatus.name,
    securitySummary = securitySummary,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun ChapterEntity.toDomain(): Chapter = Chapter(
    id = id,
    workId = workId,
    sourceId = sourceId,
    number = number,
    volume = volume,
    title = title,
    isRead = isRead,
    isDownloaded = isDownloaded,
    firstPage = firstPage,
    pageCount = pageCount,
    currentPage = currentPage,
    progressLocator = progressLocator,
    lastReadAt = lastReadAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun Chapter.toEntity(): ChapterEntity = ChapterEntity(
    id = id,
    workId = workId,
    sourceId = sourceId,
    number = number,
    volume = volume,
    title = title,
    isRead = isRead,
    isDownloaded = isDownloaded,
    firstPage = firstPage,
    pageCount = pageCount,
    currentPage = currentPage,
    progressLocator = progressLocator,
    lastReadAt = lastReadAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun AnnotationEntity.toDomain(): Annotation = Annotation(
    id = id,
    workId = workId,
    chapterId = chapterId,
    type = parseEnumOrDefault(type, AnnotationType.NOTE),
    locatorJson = locatorJson,
    quoteText = quoteText,
    noteText = noteText,
    colorHex = colorHex,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun Annotation.toEntity(): AnnotationEntity = AnnotationEntity(
    id = id,
    workId = workId,
    chapterId = chapterId,
    type = type.name,
    locatorJson = locatorJson,
    quoteText = quoteText,
    noteText = noteText,
    colorHex = colorHex,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun CollectionEntity.toDomain(): ReadingCollection = ReadingCollection(
    id = id,
    name = name,
    description = description,
    kind = parseEnumOrDefault(kind, CollectionKind.SHELF),
    parentCollectionId = parentCollectionId,
    sortOrder = sortOrder,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun ReadingCollection.toEntity(): CollectionEntity = CollectionEntity(
    id = id,
    name = name,
    description = description,
    kind = kind.name,
    parentCollectionId = parentCollectionId,
    sortOrder = sortOrder,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun CollectionEntryEntity.toDomain(): CollectionEntry = CollectionEntry(
    collectionId = collectionId,
    workId = workId,
    rankPosition = rankPosition,
    tierLabel = tierLabel,
    updatedAt = updatedAt,
)

fun CollectionEntry.toEntity(): CollectionEntryEntity = CollectionEntryEntity(
    collectionId = collectionId,
    workId = workId,
    rankPosition = rankPosition,
    tierLabel = tierLabel,
    updatedAt = updatedAt,
)

fun ReadingSessionEntity.toDomain(): ReadingSession = ReadingSession(
    id = id,
    workId = workId,
    mediaType = parseEnumOrDefault(mediaType, MediaType.BOOK),
    startedAt = startedAt,
    endedAt = endedAt,
    durationSeconds = durationSeconds,
    pagesOrPercentDelta = pagesOrPercentDelta,
    deviceId = deviceId,
)

fun ReadingSession.toEntity(): ReadingSessionEntity = ReadingSessionEntity(
    id = id,
    workId = workId,
    mediaType = mediaType.name,
    startedAt = startedAt,
    endedAt = endedAt,
    durationSeconds = durationSeconds,
    pagesOrPercentDelta = pagesOrPercentDelta,
    deviceId = deviceId,
)
