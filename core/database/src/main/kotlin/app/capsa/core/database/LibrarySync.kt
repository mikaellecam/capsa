package app.capsa.core.database

import app.capsa.core.model.SyncChange
import app.capsa.core.model.SyncRecord
import kotlinx.serialization.json.JsonObject

/*
 * The device's side of a sync (docs/sync-engine.md, section 3), without the database so that it can be tested. The
 * server settles conflicts; here, nothing that was changed on this device may be lost before the server has seen it.
 */

internal data class SyncKey(val kind: String, val id: String, val group: String)

internal data class SyncShadow(val value: JsonObject, val rev: Long, val mustSend: Boolean = false)

/** The rows that take part in a sync, by id. */
internal class SyncedRows(works: List<WorkEntity>, sources: List<WorkSourceEntity>, chapters: List<ChapterEntity>) {
    val works = works.associateByTo(LinkedHashMap()) { it.id }
    val sources = sources.associateByTo(LinkedHashMap()) { it.id }
    val chapters = chapters.associateByTo(LinkedHashMap()) { it.id }

    /** Null when there is no such row. */
    fun groups(kind: String, id: String): Map<String, JsonObject>? = when (kind) {
        KIND_WORK -> works[id]?.toGroups()
        KIND_SOURCE -> sources[id]?.toGroups()
        KIND_CHAPTER -> chapters[id]?.toGroups()
        else -> null
    }

    fun changedAt(kind: String, id: String): Long = when (kind) {
        KIND_WORK -> works[id]?.updatedAt
        KIND_SOURCE -> sources[id]?.updatedAt
        else -> chapters[id]?.updatedAt
    } ?: 0L

    fun workIdOf(kind: String, id: String): String? = when (kind) {
        KIND_WORK -> id
        KIND_SOURCE -> sources[id]?.workId
        else -> chapters[id]?.workId
    }

    /** `updatedAt` stays: it is the time of the last change made here, which may still have to be sent. */
    fun set(record: SyncRecord) {
        val (id, at) = record.id to record.changedAt
        when (record.kind) {
            KIND_WORK -> works[id] = (works[id] ?: newWork(id, at)).withGroup(record.group, record.value, at)
            KIND_SOURCE -> sources[id] = (sources[id] ?: newSource(id, at)).withGroup(record.group, record.value, at)
            KIND_CHAPTER ->
                chapters[id] = (chapters[id] ?: newChapter(id, at)).withGroup(record.group, record.value, at)
        }
    }
}

/** What has to be sent: every group that is not what was last agreed on. */
internal fun changesToSend(rows: SyncedRows, shadow: Map<SyncKey, SyncShadow>): List<SyncChange> =
    shadow.keys.groupBy({ it.kind to it.id }, { it.group }).flatMap { (record, groups) ->
        val (kind, id) = record
        val current = rows.groups(kind, id).orEmpty()
        groups.filterNot { isServerOnly(kind, it) }.mapNotNull { group ->
            val value = current[group]
            val agreed = shadow.getValue(SyncKey(kind, id, group))
            if (value == null || (value == agreed.value && !agreed.mustSend)) return@mapNotNull null
            SyncChange(kind, id, group, agreed.rev, rows.changedAt(kind, id), value)
        }
    }

internal class Received(
    val shadow: Map<SyncKey, SyncShadow>,
    /** Titles deleted elsewhere that stay here because of their own file. They are no longer synced. */
    val detachedWorkIds: Set<String>,
    /** The chapter that was read last on another device, for each title where that is news. */
    val placesFromElsewhere: List<ChapterEntity>,
)

/**
 * Applies what the server answered to [rows]. [sent] is what it was asked, so a change made since then is recognised
 * and kept.
 */
internal fun receive(
    rows: SyncedRows,
    before: Map<SyncKey, SyncShadow>,
    results: List<SyncRecord>,
    news: List<SyncRecord>,
    sent: List<SyncChange>,
    workIdsWithOwnFile: Set<String>,
): Received {
    val records = (results + news).mapTo(HashSet()) { it.kind to it.id }
    val wereHere = records.filterTo(HashSet()) { (kind, id) -> rows.groups(kind, id) != null }
    val lastRead = rows.chapters.values.groupBy { it.workId }
        .mapValues { (_, chapters) -> chapters.maxOf { it.lastReadAt ?: 0L } }

    val receiver = Receiver(rows, before, workIdsWithOwnFile)
    val sentValues = sent.associate { SyncKey(it.kind, it.id, it.group) to it.value }
    results.forEach { receiver.take(it, sentValues[SyncKey(it.kind, it.id, it.group)]) }
    news.forEach { receiver.take(it, sentValue = null) }
    receiver.forgetDetached()
    receiver.fillIn(wereHere)

    val places = receiver.movedChapterIds.mapNotNull { rows.chapters[it] }.groupBy { it.workId }
        .mapNotNull { (workId, chapters) ->
            chapters.maxBy { it.lastReadAt ?: 0L }.takeIf { (it.lastReadAt ?: 0L) > (lastRead[workId] ?: 0L) }
        }
    return Received(receiver.shadow, receiver.detachedWorkIds, places)
}

private class Receiver(
    private val rows: SyncedRows,
    private val before: Map<SyncKey, SyncShadow>,
    private val workIdsWithOwnFile: Set<String>,
) {
    val shadow = before.toMutableMap()
    val detachedWorkIds = mutableSetOf<String>()
    val movedChapterIds = mutableSetOf<String>()

    fun take(record: SyncRecord, sentValue: JsonObject?) {
        val key = SyncKey(record.kind, record.id, record.group)
        // Groups from a newer server are ignored.
        if (rows.workIdOf(key.kind, key.id) in detachedWorkIds || !isKnown(key)) return
        val local = rows.groups(key.kind, key.id)?.get(key.group)
        val agreed = shadow[key]
        when {
            !isUntouched(key, local, record, sentValue) ->
                shadow[key] = agreed?.copy(mustSend = true) ?: SyncShadow(record.value, rev = 0, mustSend = true)
            isDeletionOfOwnFile(record) -> detachedWorkIds += key.id
            else -> {
                rows.set(record)
                if (key.group == GROUP_POSITION && local != null && local != record.value) movedChapterIds += key.id
                // As read back, so that rounding does not look like a change.
                val value = rows.groups(key.kind, key.id)?.get(key.group) ?: record.value
                shadow[key] = SyncShadow(value, record.rev)
            }
        }
    }

    /** Whether [local] holds nothing that the server has not seen. */
    private fun isUntouched(key: SyncKey, local: JsonObject?, record: SyncRecord, sentValue: JsonObject?): Boolean {
        if (local == null || isServerOnly(key.kind, key.group) || local == record.value) return true
        if (sentValue != null) return local == sentValue
        val agreed = shadow[key]
        // Without one it is from before this server: adding a title is what brings it back.
        return if (agreed != null) local == agreed.value && !agreed.mustSend else key.group == GROUP_DELETED
    }

    private fun isDeletionOfOwnFile(record: SyncRecord): Boolean {
        if (record.kind != KIND_WORK || record.group != GROUP_DELETED || record.id !in workIdsWithOwnFile) return false
        val work = rows.works[record.id] ?: return false
        val deleted = work.withGroup(GROUP_DELETED, record.value, record.changedAt)
        return work.deletedAt == null && deleted.deletedAt != null
    }

    fun forgetDetached() {
        shadow.keys.removeAll { rows.workIdOf(it.kind, it.id) in detachedWorkIds }
    }

    /** Marks the groups that the server has no value for yet. Those of a row that was already here are sent. */
    fun fillIn(wereHere: Set<Pair<String, String>>) {
        val wereSynced = before.keys.mapTo(HashSet()) { it.kind to it.id }
        val added = shadow.keys.mapTo(HashSet()) { it.kind to it.id } - wereSynced
        for ((kind, id) in added) {
            rows.groups(kind, id).orEmpty().forEach { (group, value) ->
                shadow.getOrPut(SyncKey(kind, id, group)) {
                    SyncShadow(value, rev = 0, mustSend = kind to id in wereHere)
                }
            }
        }
    }
}

private fun isKnown(key: SyncKey): Boolean = key.group in when (key.kind) {
    KIND_WORK -> setOf("details", "status", "percent", "lastRead", "rating", GROUP_COVER, GROUP_DELETED)
    KIND_SOURCE -> setOf("source", GROUP_DELETED)
    KIND_CHAPTER -> setOf("info", GROUP_POSITION, "read", GROUP_DELETED)
    else -> emptySet()
}
