package app.capsa.core.database

import java.io.File

/**
 * Picks the backup rows to write: those missing or deleted on this device, and those newer than the local row.
 * Restoring only ever adds or updates, so rows deleted in the backup are ignored.
 */
internal fun <T, K> rowsToRestore(
    backup: List<T>,
    local: List<T>,
    key: (T) -> K,
    updatedAt: (T) -> Long,
    deletedAt: (T) -> Long? = { null },
): List<T> {
    val localByKey = local.associateBy(key)
    return backup.filter { row ->
        val current = localByKey[key(row)]
        deletedAt(row) == null &&
            (current == null || deletedAt(current) != null || updatedAt(row) > updatedAt(current))
    }
}

/**
 * Maps a path from a backup to the file of the same name in [ownedDir], or null if it is not there. The path itself is
 * never trusted: it may come from another device or app variant, or from a tampered backup.
 */
internal fun locateOwnedFile(ownedDir: File, backupPath: String?): String? =
    backupPath?.let { File(ownedDir, File(it).name) }?.takeIf { it.isFile }?.absolutePath
