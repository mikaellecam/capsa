package app.capsa.core.database

import androidx.room.withTransaction
import app.capsa.core.model.Chapter
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.SyncAnswer
import app.capsa.core.model.SyncChange
import app.capsa.core.model.SyncRecord
import app.capsa.core.model.SyncRequest
import app.capsa.core.model.Work
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** [address] is the one of the cover on the server, and changes with the image. */
data class ServerCover(val work: Work, val address: String)

interface SyncRepository {
    /** The chapter that was just read on another device, when it was read later than anything of its title here. */
    val placesFromElsewhere: SharedFlow<Chapter>

    /**
     * Exchanges changes with the server until neither side has any left. Only titles that came from the server take
     * part. What [send] throws ends the sync, and the next one goes on from there.
     */
    suspend fun syncLibrary(accountName: String, send: suspend (SyncRequest) -> SyncAnswer)

    /** Of every title in the library that came from the server. */
    suspend fun getServerCovers(): List<ServerCover>

    suspend fun setCover(workId: String, path: String)

    /** Records where the copy of a server's file is on this device, or for null that there is none. */
    suspend fun setKeptFile(sourceId: String, path: String?, status: SecurityStatus, summary: String?)
}

private const val MAX_CHANGES = 1000
private const val MAX_ROUNDS = 200

/** Older versions of Android refuse longer lists. */
private const val MAX_IDS = 900

internal class RoomSyncRepository(private val database: CapsaDatabase) : SyncRepository {
    private val dao = database.syncDao()
    private val _placesFromElsewhere = MutableSharedFlow<Chapter>(extraBufferCapacity = 16)
    override val placesFromElsewhere: SharedFlow<Chapter> = _placesFromElsewhere.asSharedFlow()

    override suspend fun syncLibrary(accountName: String, send: suspend (SyncRequest) -> SyncAnswer) {
        var state = openState(accountName)
        // Groups that this server is too old to know. They stay marked as unsent.
        val unanswered = mutableSetOf<SyncKey>()
        var hasMore = true
        repeat(MAX_ROUNDS) {
            val changes = database.withTransaction { changesToSend(loadRows(emptyList()), loadShadow()) }
                .filterNot { it.key() in unanswered }
                .take(MAX_CHANGES)
            if (changes.isEmpty() && !hasMore) return
            val answer = send(SyncRequest(state.epoch, state.cursor, System.currentTimeMillis(), changes))
            state = if (answer.startOver) startOver(state, answer.epoch) else apply(state, answer, changes)
            hasMore = answer.more || answer.startOver
            if (!answer.startOver) unanswered += changes.map { it.key() } - answer.results.map { it.key() }.toSet()
        }
    }

    /** What was agreed on with another account says nothing about this one. */
    private suspend fun openState(accountName: String): SyncStateEntity = database.withTransaction {
        dao.getState()?.takeIf { it.accountName == accountName }
            ?: SyncStateEntity(accountName = accountName, epoch = null, cursor = 0).also {
                dao.forgetAll()
                dao.upsertState(it)
            }
    }

    private suspend fun startOver(state: SyncStateEntity, epoch: String): SyncStateEntity = database.withTransaction {
        // The same server has an older copy of its database back, so it may have forgotten anything.
        if (state.epoch == epoch) dao.sendEverythingAgain() else dao.forgetAll()
        state.copy(epoch = epoch, cursor = 0).also { dao.upsertState(it) }
    }

    private suspend fun apply(
        state: SyncStateEntity,
        answer: SyncAnswer,
        sent: List<SyncChange>,
    ): SyncStateEntity {
        val (newState, places) = database.withTransaction {
            val rows = loadRows(answer.results + answer.changes)
            val (works, sources, chapters) = Triple(rows.works.toMap(), rows.sources.toMap(), rows.chapters.toMap())
            val before = loadShadow()
            val received = receive(
                rows = rows,
                before = before,
                results = answer.results,
                news = answer.changes,
                sent = sent,
                workIdsWithOwnFile = database.serverCopyDao().getWorkIdsWithOwnFile().toSet(),
            )
            database.workSourceDao().upsertSources(rows.sources.values.filter { it != sources[it.id] })
            database.chapterDao().upsertChapters(rows.chapters.values.filter { it != chapters[it.id] })
            // Last, because they are what makes a title visible.
            database.workDao().upsertWorks(rows.works.values.filter { it != works[it.id] })
            (before.keys - received.shadow.keys).map { it.kind to it.id }.distinct()
                .forEach { (kind, id) -> dao.forget(kind, id) }
            dao.upsertShadow(received.shadow.filter { (key, value) -> value != before[key] }.map(::toEntity))
            val newState = state.copy(epoch = answer.epoch, cursor = answer.cursor)
            dao.upsertState(newState)
            newState to received.placesFromElsewhere
        }
        places.forEach { _placesFromElsewhere.emit(it.toDomain()) }
        return newState
    }

    /** Every row that is synced, and those that [also] talks about. */
    private suspend fun loadRows(also: List<SyncRecord>): SyncedRows {
        fun ids(kind: String) = also.filter { it.kind == kind }.map { it.id }.distinct().chunked(MAX_IDS)
        return SyncedRows(
            works = dao.getSyncedWorks() + ids(KIND_WORK).flatMap { dao.getWorks(it) },
            sources = dao.getSyncedSources() + ids(KIND_SOURCE).flatMap { dao.getSources(it) },
            chapters = dao.getSyncedChapters() + ids(KIND_CHAPTER).flatMap { dao.getChapters(it) },
        )
    }

    private suspend fun loadShadow(): Map<SyncKey, SyncShadow> = dao.getShadow().associate {
        SyncKey(it.kind, it.recordId, it.groupName) to
            SyncShadow(CapsaJson.parseToJsonElement(it.value).jsonObject, it.rev, it.mustSend)
    }

    private fun toEntity(entry: Map.Entry<SyncKey, SyncShadow>) = entry.let { (key, shadow) ->
        SyncShadowEntity(key.kind, key.id, key.group, shadow.value.toString(), shadow.rev, shadow.mustSend)
    }

    override suspend fun getServerCovers(): List<ServerCover> {
        val addresses = loadShadow().filterKeys { it.kind == KIND_WORK && it.group == GROUP_COVER }
            .mapKeys { it.key.id }
            .mapValues { (it.value.value["address"] as? JsonPrimitive)?.contentOrNull }
        return dao.getSyncedWorks().filter { it.deletedAt == null }.mapNotNull { work ->
            addresses[work.id]?.let { ServerCover(work.toDomain(), it) }
        }
    }

    override suspend fun setCover(workId: String, path: String) = database.serverCopyDao().setCover(workId, path)

    override suspend fun setKeptFile(sourceId: String, path: String?, status: SecurityStatus, summary: String?) =
        database.serverCopyDao().setKeptFile(sourceId, path, status.name, summary)
}

private fun SyncChange.key() = SyncKey(kind, id, group)

private fun SyncRecord.key() = SyncKey(kind, id, group)
