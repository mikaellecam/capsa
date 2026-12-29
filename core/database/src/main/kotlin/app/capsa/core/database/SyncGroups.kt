package app.capsa.core.database

import app.capsa.core.model.ReadingStatus
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/*
 * How rows are cut into the groups that are synced (docs/sync-engine.md, section 2). Whatever is missing here stays on
 * the device: paths, security results, personal notes until they can be merged.
 */

internal const val KIND_WORK = "work"
internal const val KIND_SOURCE = "source"
internal const val KIND_CHAPTER = "chapter"
internal const val GROUP_DELETED = "deleted"
internal const val GROUP_COVER = "cover"
internal const val GROUP_POSITION = "position"

/** Whether only the server changes this group, because it describes the server's own files. */
internal fun isServerOnly(kind: String, group: String): Boolean =
    group in setOf(GROUP_COVER, "source", "info") || (group == GROUP_DELETED && kind != KIND_WORK)

internal fun WorkEntity.toGroups(): Map<String, JsonObject> = mapOf(
    "details" to buildJsonObject {
        put("mediaType", mediaType)
        put("title", title)
        put("sortTitle", sortTitle)
        put("originalTitle", originalTitle)
        put("authors", CapsaJson.parseToJsonElement(authorsJson))
        put("description", description)
        put("tags", CapsaJson.parseToJsonElement(tagsJson))
        put("externalIds", CapsaJson.parseToJsonElement(externalIdsJson))
    },
    "status" to buildJsonObject {
        put("status", status)
        put("startedAt", startedAt)
        put("finishedAt", finishedAt)
    },
    "percent" to buildJsonObject {
        put("round", readingRound)
        put("percent", progressPercent)
    },
    "lastRead" to buildJsonObject {
        put("lastReadAt", lastReadAt)
        put("chapterLabel", currentChapterLabel)
    },
    "rating" to buildJsonObject { put("rating", personalRating) },
    GROUP_DELETED to deletedGroup(deletedAt),
)

internal fun WorkSourceEntity.toGroups(): Map<String, JsonObject> = mapOf(
    "source" to buildJsonObject {
        put("workId", workId)
        put("type", sourceType)
        put("name", displayName)
        put("fileId", uriOrRemoteId)
        put("format", format)
        put("hash", contentHash)
    },
    GROUP_DELETED to deletedGroup(deletedAt),
)

internal fun ChapterEntity.toGroups(): Map<String, JsonObject> = mapOf(
    "info" to buildJsonObject {
        put("workId", workId)
        put("sourceId", sourceId)
        put("volume", volume)
        put("number", number)
        put("title", title)
        put("firstPage", firstPage)
        put("pageCount", pageCount)
    },
    GROUP_POSITION to buildJsonObject {
        put("locator", progressLocator?.let(::parseLocator) ?: JsonNull)
        put("currentPage", currentPage)
        put("lastReadAt", lastReadAt)
    },
    "read" to buildJsonObject { put("isRead", isRead) },
    GROUP_DELETED to deletedGroup(deletedAt),
)

/** Everything else, such as a cover's address, has no place in the row. */
internal fun WorkEntity.withGroup(group: String, value: JsonObject, changedAt: Long): WorkEntity = when (group) {
    "details" -> copy(
        mediaType = value.text("mediaType") ?: mediaType,
        title = value.text("title") ?: title,
        sortTitle = value.text("sortTitle") ?: value.text("title") ?: sortTitle,
        originalTitle = value.text("originalTitle"),
        authorsJson = (value["authors"] as? JsonArray ?: JsonArray(emptyList())).toString(),
        description = value.text("description"),
        tagsJson = (value["tags"] as? JsonArray ?: JsonArray(emptyList())).toString(),
        externalIdsJson = (value["externalIds"] as? JsonObject ?: JsonObject(emptyMap())).toString(),
    )
    "status" -> copy(
        status = value.text("status") ?: status,
        startedAt = value.primitive("startedAt")?.longOrNull,
        finishedAt = value.primitive("finishedAt")?.longOrNull,
    )
    "percent" -> copy(
        readingRound = value.primitive("round")?.intOrNull ?: 0,
        progressPercent = (value.primitive("percent")?.floatOrNull ?: 0f).coerceIn(0f, 1f),
    )
    "lastRead" -> copy(
        lastReadAt = value.primitive("lastReadAt")?.longOrNull,
        currentChapterLabel = value.text("chapterLabel"),
    )
    "rating" -> copy(personalRating = value.primitive("rating")?.floatOrNull?.coerceIn(0f, 10f))
    GROUP_DELETED -> copy(deletedAt = value.deletedAt(changedAt))
    else -> this
}

internal fun WorkSourceEntity.withGroup(group: String, value: JsonObject, changedAt: Long): WorkSourceEntity =
    when (group) {
        "source" -> copy(
            workId = value.text("workId").orEmpty(),
            sourceType = value.text("type") ?: sourceType,
            displayName = value.text("name").orEmpty(),
            uriOrRemoteId = value.text("fileId").orEmpty(),
            // The server gives the pages of every kind of comic in the same way.
            format = value.text("format")?.takeUnless { it == "CBR" || it == "CB7" } ?: "CBZ",
            contentHash = value.text("hash"),
            // The copy on this device is of another version, whose volumes may start elsewhere.
            localCachePath = localCachePath.takeIf { value.text("hash") == contentHash },
            securityStatus = if (value.text("hash") == contentHash) securityStatus else "UNVERIFIED",
            securitySummary = securitySummary.takeIf { value.text("hash") == contentHash },
        )
        GROUP_DELETED -> copy(deletedAt = value.deletedAt(changedAt))
        else -> this
    }

internal fun ChapterEntity.withGroup(group: String, value: JsonObject, changedAt: Long): ChapterEntity = when (group) {
    "info" -> copy(
        workId = value.text("workId").orEmpty(),
        sourceId = value.text("sourceId").orEmpty(),
        volume = value.primitive("volume")?.floatOrNull,
        number = value.primitive("number")?.floatOrNull,
        title = value.text("title").orEmpty(),
        firstPage = (value.primitive("firstPage")?.intOrNull ?: 0).coerceAtLeast(0),
        pageCount = (value.primitive("pageCount")?.intOrNull ?: 0).coerceAtLeast(0),
    )
    GROUP_POSITION -> copy(
        progressLocator = value["locator"].let { if (it is JsonPrimitive) it.contentOrNull else it?.toString() },
        currentPage = (value.primitive("currentPage")?.intOrNull ?: 0).coerceAtLeast(0),
        lastReadAt = value.primitive("lastReadAt")?.longOrNull,
    )
    "read" -> copy(isRead = value.primitive("isRead")?.booleanOrNull == true)
    GROUP_DELETED -> copy(deletedAt = value.deletedAt(changedAt))
    else -> this
}

/*
 * Rows for records never seen here. They count as deleted until the server says otherwise, so a title whose details
 * have not all arrived is not shown.
 */

internal fun newWork(id: String, changedAt: Long) = WorkEntity(
    id = id,
    mediaType = "MANGA",
    title = "",
    sortTitle = "",
    originalTitle = null,
    authorsJson = "[]",
    description = null,
    tagsJson = "[]",
    coverLocalPath = null,
    coverRemoteUrl = null,
    status = ReadingStatus.PLAN_TO_READ.name,
    personalRating = null,
    personalNotes = null,
    wishlistOrder = null,
    progressPercent = 0f,
    currentChapterLabel = null,
    externalSourceLabel = "Capsa Server",
    externalIdsJson = "{}",
    startedAt = null,
    finishedAt = null,
    lastReadAt = null,
    updatedAt = changedAt,
    deletedAt = changedAt,
)

internal fun newSource(id: String, changedAt: Long) = WorkSourceEntity(
    id = id,
    workId = "",
    sourceType = "CAPSA_SERVER",
    displayName = "",
    uriOrRemoteId = "",
    format = "CBZ",
    localCachePath = null,
    contentHash = null,
    securityStatus = "UNVERIFIED",
    securitySummary = null,
    updatedAt = changedAt,
    deletedAt = changedAt,
)

internal fun newChapter(id: String, changedAt: Long) = ChapterEntity(
    id = id,
    workId = "",
    sourceId = "",
    number = null,
    volume = null,
    title = "",
    isRead = false,
    isDownloaded = false,
    firstPage = 0,
    pageCount = 0,
    currentPage = 0,
    progressLocator = null,
    lastReadAt = null,
    updatedAt = changedAt,
    deletedAt = changedAt,
)

private fun deletedGroup(deletedAt: Long?) = buildJsonObject { put(GROUP_DELETED, deletedAt != null) }

private fun JsonObject.deletedAt(changedAt: Long): Long? =
    changedAt.takeIf { primitive(GROUP_DELETED)?.booleanOrNull == true }

/** Older versions stored plain text here, which is sent as it is. */
private fun parseLocator(locator: String): JsonElement =
    runCatching { CapsaJson.parseToJsonElement(locator) as? JsonObject }.getOrNull() ?: JsonPrimitive(locator)

private fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive

private fun JsonObject.text(key: String): String? = primitive(key)?.contentOrNull
