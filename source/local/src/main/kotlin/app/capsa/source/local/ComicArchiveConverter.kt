package app.capsa.source.local

import app.capsa.core.model.FileFormat
import app.capsa.core.model.FindingSeverity
import app.capsa.core.model.SecurityFinding
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.core.security.PreImportSecurityGate
import app.capsa.core.security.SecurityGateLimits
import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import me.zhanghai.android.libarchive.ArchiveException
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.zip.ZipException

/** Repacks CBR and CB7 comics as CBZ, the only comic archive the readers open. */
object ComicArchiveConverter {
    private const val READ_BLOCK_BYTES = 65_536L

    /**
     * Replaces [file] with a CBZ holding its pages when it is a RAR or 7-Zip archive, and leaves anything else alone.
     * The result still has to pass the security gate. Returns a report only when the comic can't be converted.
     */
    fun convertInPlace(file: File, displayName: String, startMs: Long): SecurityReport? {
        val format = formatOf(file) ?: return null
        val converted = File("${file.path}.cbz")
        return try {
            val limits = SecurityGateLimits()
            CbzRepacker(converted, limits.maxArchiveEntries, limits.maxUncompressedBytesFor(file.length())).use {
                unpack(file, it)
            }
            LocalImportSupport.moveFileReplacing(converted, file)
            null
        } catch (_: EncryptedComicException) {
            failure(displayName, format, startMs, "Password-protected comic", ENCRYPTED_ADVICE)
        } catch (_: OversizedComicException) {
            failure(displayName, format, startMs, "Comic unpacks to far more than its size", OVERSIZED_ADVICE)
        } catch (e: ArchiveException) {
            failure(displayName, format, startMs, "Damaged or unusual $format file", DAMAGED_ADVICE, e.message)
        } catch (e: ZipException) {
            failure(displayName, format, startMs, "Damaged or unusual $format file", DAMAGED_ADVICE, e.message)
        } finally {
            converted.delete()
        }
    }

    private fun formatOf(file: File): FileFormat? {
        val header = file.inputStream().use { it.readUpTo(HEADER_BYTES) }
        return when {
            PreImportSecurityGate.isRarMagic(header) -> FileFormat.CBR
            PreImportSecurityGate.is7zMagic(header) -> FileFormat.CB7
            else -> null
        }
    }

    private fun unpack(file: File, output: CbzRepacker) {
        val archive = Archive.readNew()
        try {
            // Only what is needed: every other format would be more native code open to untrusted files.
            Archive.readSupportFormatRar(archive)
            Archive.readSupportFormatRar5(archive)
            Archive.readSupportFormat7zip(archive)
            Archive.setCharset(archive, Charsets.UTF_8.name().toByteArray())
            Archive.readOpenFileName(archive, file.path.toByteArray(), READ_BLOCK_BYTES)
            copyEntries(archive, output)
        } catch (e: ArchiveException) {
            // With encrypted file names, not even the first entry can be read.
            if (Archive.readHasEncryptedEntries(archive) > 0) throw EncryptedComicException()
            throw e
        } finally {
            Archive.readFree(archive)
        }
    }

    private fun copyEntries(archive: Long, output: CbzRepacker) {
        val data = ArchiveDataStream(archive)
        // The native calls return 0 after the last entry.
        generateSequence { Archive.readNextHeader(archive).takeIf { it != 0L } }.forEach { entry ->
            if (ArchiveEntry.isEncrypted(entry)) throw EncryptedComicException()
            if (ArchiveEntry.filetype(entry) != ArchiveEntry.AE_IFDIR) output.add(nameOf(entry), data)
        }
    }

    private fun nameOf(entry: Long): String = ArchiveEntry.pathnameUtf8(entry)
        ?: ArchiveEntry.pathname(entry)?.toString(Charsets.UTF_8)
        ?: throw ZipException("Entry without a name")

    private fun failure(
        displayName: String,
        format: FileFormat,
        startMs: Long,
        problem: String,
        advice: String,
        detail: String? = null,
    ) = SecurityReport(
        fileName = displayName,
        detectedFormat = format,
        status = SecurityStatus.REJECTED,
        headline = "Not imported · $problem",
        summary = advice,
        findings = listOf(
            SecurityFinding("COMIC_NOT_CONVERTED", problem, detail ?: advice, FindingSeverity.BLOCKED),
        ),
        outputFilePath = null,
        durationMs = System.currentTimeMillis() - startMs,
    )

    private const val ENCRYPTED_ADVICE = "Capsa can't open protected comics. Remove the password, then import it again."
    private const val OVERSIZED_ADVICE = "Genuine comics don't do this, so Capsa stopped before it filled your storage."
    private const val DAMAGED_ADVICE = "Capsa couldn't unpack it. Try another copy, or convert it to CBZ first."
}

private class EncryptedComicException : Exception()

/** The current entry's content. */
private class ArchiveDataStream(private val archive: Long) : InputStream() {
    private val buffer = ByteBuffer.allocateDirect(DEFAULT_BUFFER_SIZE)

    override fun read(): Int {
        val single = ByteArray(1)
        return if (read(single, 0, 1) < 0) -1 else single[0].toInt() and 0xff
    }

    override fun read(target: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        buffer.clear().limit(minOf(length, buffer.capacity()))
        Archive.readData(archive, buffer)
        buffer.flip()
        val count = buffer.remaining()
        buffer.get(target, offset, count)
        return if (count == 0) -1 else count
    }
}
