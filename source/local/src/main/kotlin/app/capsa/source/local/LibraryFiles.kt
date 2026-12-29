package app.capsa.source.local

import android.content.Context
import android.util.Log
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.FileFormat
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.WorkSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

/** Names the files a folder import refused, so they can be found again; null when there are none. */
fun blockedFilesLabel(reports: List<SecurityReport>): String? {
    val names = reports.filter { it.status == SecurityStatus.REJECTED }.map { it.fileName }
    if (names.isEmpty()) return null
    val more = names.size - MAX_BLOCKED_NAMES
    return "Not imported: " + names.take(MAX_BLOCKED_NAMES).joinToString() + if (more > 0) " and $more more." else "."
}

private const val MAX_BLOCKED_NAMES = 5

/** Capsa's own copies of imported books (`filesDir/library`) and covers (`filesDir/covers`). */
object LibraryFiles {
    private const val COMPARE_BUFFER_SIZE = 65_536
    internal const val SERVER_PREFIX = "server-"

    /**
     * Frees the storage of every source and work that has been removed. Call it after marking rows deleted:
     * it works from the database, so a purge that was interrupted is completed by the next one.
     */
    suspend fun purgeRemoved(context: Context, repository: CapsaRepository) {
        withContext(NonCancellable + Dispatchers.IO) {
            deleteRemoved(
                removedPaths = repository.getRemovedFilePaths(),
                livePaths = repository.getLiveFilePaths(),
                ownedDirs = listOf("library", "covers").map { File(context.filesDir, it) },
            )
        }
    }

    /** Deletes copies of a Capsa Server's files that no title uses any more. The server still has them. */
    suspend fun deleteUnusedServerFiles(context: Context, repository: CapsaRepository) {
        withContext(NonCancellable + Dispatchers.IO) {
            val copies = File(context.filesDir, "library").listFiles { file -> file.name.startsWith(SERVER_PREFIX) }
            if (copies.isNullOrEmpty()) return@withContext
            val live = repository.getLiveFilePaths().mapTo(HashSet()) { File(it).canonicalFile }
            copies.filter { it.canonicalFile !in live }.forEach { it.delete() }
        }
    }

    /** Paths can come from a restored backup, so only files directly inside [ownedDirs] are ever deleted. */
    internal fun deleteRemoved(removedPaths: List<String>, livePaths: List<String>, ownedDirs: List<File>) {
        val owned = ownedDirs.mapTo(HashSet()) { it.canonicalFile }
        val live = livePaths.mapTo(HashSet()) { File(it).canonicalFile }
        removedPaths.map { File(it).canonicalFile }
            .filter { file -> file !in live && owned.any { it == file.parentFile } }
            .forEach { it.delete() }
    }

    /** Returns the source whose stored file has exactly the same bytes as [file], if there is one. */
    fun findIdentical(file: File, sources: List<WorkSource>): WorkSource? = sources.firstOrNull { source ->
        val stored = source.localCachePath?.let(::File)
        stored != null && stored.length() == file.length() && stored.isFile && hasSameBytes(stored, file)
    }

    /** SHA-256 in lowercase hex. */
    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val chunk = ByteArray(COMPARE_BUFFER_SIZE)
            while (true) {
                val read = input.read(chunk)
                if (read < 0) break
                digest.update(chunk, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    /** Hashes the files imported before hashes were recorded. Once that is done, it finds nothing left to read. */
    suspend fun fillMissingHashes(repository: CapsaRepository) = withContext(Dispatchers.IO) {
        repository.getLiveFileSources().filter { it.contentHash == null }.forEach { source ->
            ensureActive()
            hashOfOriginal(source)?.let { repository.setMissingContentHash(source.id, it) }
        }
    }

    /** Null when the original can't be read: a converted comic no longer has its CBR or CB7 file. */
    internal fun hashOfOriginal(source: WorkSource): String? {
        val stored = source.localCachePath?.let(::File)?.takeIf { it.isFile } ?: return null
        return try {
            if (source.format == FileFormat.CBZ && CbzRepacker.isRepacked(stored)) null else sha256(stored)
        } catch (e: IOException) {
            // Most likely deleted in the meantime. If not, the next start tries again.
            Log.w("LibraryFiles", "Could not hash the file of source ${source.id}", e)
            null
        }
    }

    fun duplicateReport(displayName: String, existing: WorkSource, startMs: Long): SecurityReport = SecurityReport(
        fileName = displayName,
        detectedFormat = existing.format,
        status = existing.securityStatus,
        headline = "Already in your library",
        summary = "This file is identical to one you imported before, so no second copy was made.",
        outputFilePath = existing.localCachePath,
        workId = existing.workId,
        isDuplicate = true,
        durationMs = System.currentTimeMillis() - startMs,
    )

    /** Expects files of equal length. */
    private fun hasSameBytes(a: File, b: File): Boolean =
        DataInputStream(a.inputStream()).use { left ->
            DataInputStream(b.inputStream()).use { right ->
                val leftChunk = ByteArray(COMPARE_BUFFER_SIZE)
                val rightChunk = ByteArray(COMPARE_BUFFER_SIZE)
                var remaining = a.length()
                var isSame = true
                while (isSame && remaining > 0) {
                    val count = minOf(remaining, COMPARE_BUFFER_SIZE.toLong()).toInt()
                    left.readFully(leftChunk, 0, count)
                    right.readFully(rightChunk, 0, count)
                    isSame = leftChunk.contentEquals(rightChunk)
                    remaining -= count
                }
                isSame
            }
        }
}
