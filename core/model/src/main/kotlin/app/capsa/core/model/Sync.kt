package app.capsa.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/*
 * What a device and its Capsa Server tell each other (docs/server-spec.md, section 5). A record is a title, a file or a
 * part, and it travels in groups that change independently.
 */

@Serializable
data class SyncRequest(
    /** The server that [cursor] is about, or null the first time. */
    val epoch: String? = null,
    /** The last revision received. */
    val cursor: Long = 0,
    val clientNow: Long,
    val changes: List<SyncChange> = emptyList(),
)

@Serializable
data class SyncChange(
    val kind: String,
    val id: String,
    val group: String,
    /** The revision that the change was made on top of. */
    val baseRev: Long,
    val changedAt: Long,
    val value: JsonObject,
)

@Serializable
data class SyncRecord(
    val kind: String,
    val id: String,
    val group: String,
    val rev: Long,
    val changedAt: Long,
    val value: JsonObject,
)

@Serializable
data class SyncAnswer(
    val epoch: String,
    /** The cursor is not from this server, or from before an older copy of its database was put back. */
    val startOver: Boolean = false,
    val cursor: Long,
    /** What now counts, for every change that was sent. */
    val results: List<SyncRecord> = emptyList(),
    /** What changed since the last time. */
    val changes: List<SyncRecord> = emptyList(),
    val more: Boolean = false,
)
