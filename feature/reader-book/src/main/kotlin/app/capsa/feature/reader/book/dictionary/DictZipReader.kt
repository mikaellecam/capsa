package app.capsa.feature.reader.book.dictionary

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater
import kotlin.math.min

/**
 * Random-access reader for StarDict `.dict` (uncompressed) and `.dict.dz` (RFC 1952 DictZip)
 * data files.
 *
 * When a `.dict.dz` file contains a valid `RA` extra subfield chunk table, lookups seek directly
 * to the minimal compressed chunks and decompress in milliseconds. Plain `.gz` files without the
 * `RA` header transparently fall back to streaming decompression.
 */
internal class DictZipReader private constructor(
    private val file: File,
    private val isCompressed: Boolean,
    private val raHeader: DictZipHeader?,
) : Closeable {

    private data class DictZipHeader(
        val chunkLength: Int,
        val chunkOffsets: LongArray,
        val chunkSizes: IntArray,
    )

    private val lock = Any()
    private val raf: RandomAccessFile? = if (!isCompressed || raHeader != null) {
        RandomAccessFile(file, "r")
    } else {
        null
    }

    fun readRange(offset: Long, length: Int): ByteArray {
        if (offset < 0L || length <= 0 || length > MAX_ENTRY_BYTES) return ByteArray(0)
        return synchronized(lock) {
            when {
                !isCompressed -> readPlainRange(offset, length)
                raHeader != null -> readDictZipRange(raHeader, offset, length)
                else -> readFallbackGzipRange(offset, length)
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            runCatching { raf?.close() }
        }
    }

    private fun readPlainRange(offset: Long, length: Int): ByteArray {
        val randomAccess = raf ?: return ByteArray(0)
        val fileLen = randomAccess.length()
        if (offset >= fileLen) return ByteArray(0)
        val safeLen = min(length.toLong(), fileLen - offset).toInt()
        val buffer = ByteArray(safeLen)
        randomAccess.seek(offset)
        randomAccess.readFully(buffer)
        return buffer
    }

    private fun readDictZipRange(header: DictZipHeader, offset: Long, length: Int): ByteArray {
        val randomAccess = raf ?: return ByteArray(0)
        val chunkLen = header.chunkLength.coerceAtLeast(1)
        val firstChunk = (offset / chunkLen).toInt()
        val lastChunk = ((offset + length - 1) / chunkLen).toInt()
        if (firstChunk < 0 || firstChunk >= header.chunkOffsets.size) return ByteArray(0)

        val endChunk = min(lastChunk, header.chunkOffsets.lastIndex)
        val output = ByteArrayOutputStream(length)
        var remaining = length
        var offsetInChunk = (offset % chunkLen).toInt()

        var chunkIdx = firstChunk
        while (chunkIdx <= endChunk && remaining > 0) {
            val decompressed = inflateChunk(
                randomAccess = randomAccess,
                fileOffset = header.chunkOffsets[chunkIdx],
                compressedSize = header.chunkSizes[chunkIdx],
                expectedChunkLen = chunkLen,
            )
            if (offsetInChunk >= decompressed.size) break
            val available = decompressed.size - offsetInChunk
            val toCopy = min(remaining, available)
            output.write(decompressed, offsetInChunk, toCopy)
            remaining -= toCopy
            offsetInChunk = 0
            chunkIdx++
        }
        return output.toByteArray()
    }

    private fun inflateChunk(
        randomAccess: RandomAccessFile,
        fileOffset: Long,
        compressedSize: Int,
        expectedChunkLen: Int,
    ): ByteArray {
        val compressed = ByteArray(compressedSize)
        randomAccess.seek(fileOffset)
        randomAccess.readFully(compressed)

        val inflater = Inflater(true)
        return try {
            inflater.setInput(compressed)
            val out = ByteArrayOutputStream(expectedChunkLen)
            val scratch = ByteArray(INFLATE_BUFFER_BYTES)
            while (!inflater.finished() && !inflater.needsInput()) {
                val count = inflater.inflate(scratch)
                if (count <= 0) break
                out.write(scratch, 0, count)
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    private fun readFallbackGzipRange(offset: Long, length: Int): ByteArray = runCatching {
        GZIPInputStream(FileInputStream(file)).use { gzip ->
            skipFully(gzip, offset)
            val out = ByteArrayOutputStream(length)
            val buf = ByteArray(INFLATE_BUFFER_BYTES)
            var remaining = length
            while (remaining > 0) {
                val read = gzip.read(buf, 0, min(buf.size, remaining))
                if (read <= 0) break
                out.write(buf, 0, read)
                remaining -= read
            }
            out.toByteArray()
        }
    }.getOrDefault(ByteArray(0))

    private fun skipFully(gzip: GZIPInputStream, bytesToSkip: Long) {
        var left = bytesToSkip
        val sink = ByteArray(INFLATE_BUFFER_BYTES)
        while (left > 0) {
            val skipped = gzip.read(sink, 0, min(sink.size.toLong(), left).toInt())
            if (skipped <= 0) break
            left -= skipped
        }
    }

    companion object {
        private const val GZIP_MAGIC_0 = 0x1F
        private const val GZIP_MAGIC_1 = 0x8B
        private const val FLAG_FEXTRA = 0x04
        private const val FLAG_FNAME = 0x08
        private const val FLAG_FCOMMENT = 0x10
        private const val FLAG_FHCRC = 0x02
        private const val INFLATE_BUFFER_BYTES = 4096
        private const val MAX_ENTRY_BYTES = 512 * 1024

        fun open(file: File): DictZipReader {
            val isDz = file.name.endsWith(".dz", ignoreCase = true) ||
                file.name.endsWith(".gz", ignoreCase = true)
            val header = if (isDz) parseDictZipHeader(file) else null
            return DictZipReader(file = file, isCompressed = isDz, raHeader = header)
        }

        private fun parseDictZipHeader(file: File): DictZipHeader? = runCatching {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 12) return@use null
                val id0 = raf.readUnsignedByte()
                val id1 = raf.readUnsignedByte()
                if (id0 != GZIP_MAGIC_0 || id1 != GZIP_MAGIC_1) return@use null
                raf.readUnsignedByte() // CM (deflate)
                val flags = raf.readUnsignedByte()
                raf.skipBytes(6) // MTIME (4) + XFL (1) + OS (1)
                if ((flags and FLAG_FEXTRA) == 0) return@use null

                val xlen = readUInt16LE(raf)
                val extraEnd = raf.filePointer + xlen
                val raMeta = readRaSubfield(raf, extraEnd) ?: return@use null
                raf.seek(extraEnd)
                skipOptionalGzipFields(raf, flags)

                val dataStart = raf.filePointer
                val offsets = LongArray(raMeta.chunkSizes.size)
                var cursor = dataStart
                for (i in raMeta.chunkSizes.indices) {
                    offsets[i] = cursor
                    cursor += raMeta.chunkSizes[i]
                }
                DictZipHeader(
                    chunkLength = raMeta.chunkLength,
                    chunkOffsets = offsets,
                    chunkSizes = raMeta.chunkSizes,
                )
            }
        }.getOrNull()

        private data class RaSubfield(
            val chunkLength: Int,
            val chunkSizes: IntArray,
        )

        private fun readRaSubfield(raf: RandomAccessFile, extraEnd: Long): RaSubfield? {
            while (raf.filePointer + 4 <= extraEnd) {
                val si1 = raf.readUnsignedByte()
                val si2 = raf.readUnsignedByte()
                val subLen = readUInt16LE(raf)
                val nextSub = raf.filePointer + subLen
                if (si1 == 'R'.code && si2 == 'A'.code && subLen >= 6) {
                    val version = readUInt16LE(raf)
                    if (version != 1) return null
                    val chunkLen = readUInt16LE(raf)
                    val chunkCount = readUInt16LE(raf)
                    val sizes = IntArray(chunkCount) { readUInt16LE(raf) }
                    return RaSubfield(chunkLength = chunkLen, chunkSizes = sizes)
                }
                raf.seek(nextSub)
            }
            return null
        }

        private fun skipOptionalGzipFields(raf: RandomAccessFile, flags: Int) {
            if ((flags and FLAG_FNAME) != 0) skipNullTerminated(raf)
            if ((flags and FLAG_FCOMMENT) != 0) skipNullTerminated(raf)
            if ((flags and FLAG_FHCRC) != 0) raf.skipBytes(2)
        }

        private fun skipNullTerminated(raf: RandomAccessFile) {
            while (true) {
                val b = raf.read()
                if (b <= 0) break
            }
        }

        private fun readUInt16LE(raf: RandomAccessFile): Int {
            val lo = raf.readUnsignedByte()
            val hi = raf.readUnsignedByte()
            return lo or (hi shl 8)
        }
    }
}
