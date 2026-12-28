package app.capsa.source.local

import app.capsa.core.security.PreImportSecurityGate
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.abs

internal const val HEADER_BYTES = 32

/** The archive holds more than a comic of its size can. */
internal class OversizedComicException : Exception()

/** Writes a CBZ from the entries of another archive, keeping only page images and `ComicInfo.xml`. */
internal class CbzRepacker(
    destination: File,
    private val maxEntries: Int,
    private val maxBytes: Long,
) : Closeable {
    private val zip = ZipOutputStream(destination.outputStream().buffered()).apply {
        // Images are compressed already.
        setLevel(Deflater.NO_COMPRESSION)
    }
    private val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    private var entryCount = 0
    private var totalBytes = 0L

    fun add(name: String, content: InputStream) {
        if (++entryCount > maxEntries) throw OversizedComicException()
        val path = name.replace('\\', '/')
        val header = content.readUpTo(HEADER_BYTES)
        val isWanted = PreImportSecurityGate.isSupportedImageMagic(header) ||
            path.substringAfterLast('/').equals("ComicInfo.xml", ignoreCase = true)
        if (isWanted) {
            // A fixed date, so the same comic always gives the same file and a second import is recognized.
            zip.putNextEntry(ZipEntry(path).apply { time = FIXED_TIME_MS })
            zip.write(header)
        }
        count(header.size)
        while (true) {
            val read = content.read(buffer)
            if (read < 0) break
            // Skipped entries count too: unpacking them costs just as much time.
            count(read)
            if (isWanted) zip.write(buffer, 0, read)
        }
        if (isWanted) zip.closeEntry()
    }

    override fun close() = zip.close()

    private fun count(bytes: Int) {
        totalBytes += bytes
        if (totalBytes > maxBytes) throw OversizedComicException()
    }

    companion object {
        private const val FIXED_TIME_MS = 1_000_000_000_000L

        /** Zip dates have no time zone, so the date shifts when the phone travels. */
        private const val MAX_ZONE_SHIFT_MS = 26 * 60 * 60 * 1000L

        /** Whether [cbz] was converted from another archive, going by the date given to its pages. */
        fun isRepacked(cbz: File): Boolean = ZipFile(cbz).use { zip ->
            val first = zip.entries().asSequence().firstOrNull()
            first != null && abs(first.time - FIXED_TIME_MS) <= MAX_ZONE_SHIFT_MS
        }
    }
}

internal fun InputStream.readUpTo(limit: Int): ByteArray {
    val bytes = ByteArray(limit)
    var filled = 0
    while (filled < limit) {
        val read = read(bytes, filled, limit - filled)
        if (read < 0) break
        filled += read
    }
    return bytes.copyOf(filled)
}
