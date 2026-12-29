package app.capsa.feature.reader.image

import java.io.Closeable
import java.util.zip.ZipFile

/** The images of an open comic, by name. */
internal interface ComicImages : Closeable {
    /** Whether they come from a server: an image that could not be loaded may be there the next time. */
    val isStreamed: Boolean

    /** Blocks. Null if the image is missing, too large or can't be loaded. */
    fun read(name: String): ByteArray?

    /** Brings an image closer without returning it. Blocks. */
    fun loadAhead(name: String) = Unit
}

internal class ZipImages(private val zipFile: ZipFile) : ComicImages {
    override val isStreamed = false
    private val lock = Any()
    private var isClosed = false

    override fun read(name: String): ByteArray? = synchronized(lock) {
        val entry = if (isClosed) null else zipFile.getEntry(name)
        if (entry == null || entry.size > ComicArchivePageSource.MAX_ENTRY_BYTES) return null
        runCatching {
            zipFile.getInputStream(entry).use { input ->
                ComicArchiveUtils.readBoundedBytes(input, ComicArchivePageSource.MAX_ENTRY_BYTES)
            }
        }.getOrNull()
    }

    override fun close() = synchronized(lock) {
        isClosed = true
        runCatching { zipFile.close() }
        Unit
    }
}
