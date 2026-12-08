package app.capsa.feature.reader.image

import app.capsa.core.model.FileFormat
import app.capsa.core.model.WorkSource
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URI
import java.util.zip.ZipEntry
import kotlin.math.min

/**
 * Pure archive safety, magic-byte image format detection, natural filename sorting,
 * and bounded stream reading helpers for [ComicArchivePageSource].
 */
internal object ComicArchiveUtils {
    private val JPEG_SIGNATURE = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(),
        0x50,
        0x4E,
        0x47,
        0x0D,
        0x0A,
        0x1A,
        0x0A,
    )
    private val GIF87A_SIGNATURE = "GIF87a".encodeToByteArray()
    private val GIF89A_SIGNATURE = "GIF89a".encodeToByteArray()
    private val RIFF_SIGNATURE = "RIFF".encodeToByteArray()
    private val WEBP_SIGNATURE = "WEBP".encodeToByteArray()
    private val FTYP_SIGNATURE = "ftyp".encodeToByteArray()
    private val AVIF_BRAND = "avif".encodeToByteArray()
    private val AVIS_BRAND = "avis".encodeToByteArray()

    fun resolveLocalCbzFile(sources: List<WorkSource>): File? {
        return sources
            .asSequence()
            .filter { it.format == FileFormat.CBZ && it.deletedAt == null }
            .flatMap { source -> sequenceOf(source.localCachePath, source.uriOrRemoteId) }
            .filterNotNull()
            .mapNotNull { raw -> resolveReadableLocalFile(raw) }
            .firstOrNull()
    }

    fun isReadableLocalFile(file: File): Boolean {
        return file.exists() && file.isFile && file.canRead()
    }

    fun isSafeImageCandidateEntry(entry: ZipEntry): Boolean {
        if (entry.isDirectory || entry.size > ComicArchivePageSource.MAX_ENTRY_BYTES) return false
        val name = entry.name
        if (name.isBlank() || hasUnsafePathSegment(name)) return false
        val fileName = name.substringAfterLast('/')
        return !fileName.startsWith(".")
    }

    fun detectImageFormat(header: ByteArray, length: Int = header.size): ComicImageFormat? {
        val len = min(length, header.size)
        if (len < 3) return null
        return when {
            matchesSignature(header, len, 0, JPEG_SIGNATURE) -> ComicImageFormat.JPEG
            matchesSignature(header, len, 0, PNG_SIGNATURE) -> ComicImageFormat.PNG
            isGifHeader(header, len) -> ComicImageFormat.GIF
            isWebpHeader(header, len) -> ComicImageFormat.WEBP
            isAvifHeader(header, len) -> ComicImageFormat.AVIF
            else -> null
        }
    }

    fun naturalCompare(a: String, b: String): Int {
        var ia = 0
        var ib = 0
        var zeroPadTieBreaker = 0
        var diff = 0

        while (diff == 0 && ia < a.length && ib < b.length) {
            val ca = a[ia]
            val cb = b[ib]
            if (ca.isDigit() && cb.isDigit()) {
                val endA = findDigitRunEnd(a, ia)
                val endB = findDigitRunEnd(b, ib)
                diff = compareNumericRuns(a, ia, endA, b, ib, endB)
                if (diff == 0 && zeroPadTieBreaker == 0) {
                    zeroPadTieBreaker = (endA - ia) - (endB - ib)
                }
                ia = endA
                ib = endB
            } else {
                diff = ca.lowercaseChar() - cb.lowercaseChar()
                ia++
                ib++
            }
        }

        return when {
            diff != 0 -> diff
            ia < a.length -> 1
            ib < b.length -> -1
            zeroPadTieBreaker != 0 -> zeroPadTieBreaker
            else -> a.compareTo(b)
        }
    }

    fun readHeaderBytes(stream: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(maxBytes)
        var total = 0
        var read = stream.read(buffer, 0, maxBytes)
        while (read > 0 && total < maxBytes) {
            total += read
            read = if (total < maxBytes) {
                stream.read(buffer, total, maxBytes - total)
            } else {
                0
            }
        }
        return if (total == maxBytes) buffer else buffer.copyOf(total)
    }

    fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0
        var read = stream.read(chunk)
        while (read > 0) {
            total += read
            if (total > maxBytes) return null
            out.write(chunk, 0, read)
            read = stream.read(chunk)
        }
        return out.toByteArray()
    }

    private fun resolveReadableLocalFile(raw: String): File? {
        if (raw.isBlank() || isRemoteOrPlaceholderUri(raw)) return null
        val file = if (raw.startsWith("file://")) {
            runCatching { File(URI(raw)) }.getOrNull()
        } else {
            File(raw)
        }
        return file?.takeIf { isReadableLocalFile(it) }
    }

    private fun isRemoteOrPlaceholderUri(raw: String): Boolean {
        return raw.startsWith("sample://") ||
            raw.startsWith("content://") ||
            raw.startsWith("http")
    }

    private fun hasUnsafePathSegment(name: String): Boolean {
        val isTraversal = name.startsWith("/") || name.contains("..")
        val isMacMetadata = name.startsWith("__MACOSX/") || name.contains("/__MACOSX/")
        return isTraversal || isMacMetadata
    }

    private fun isGifHeader(header: ByteArray, len: Int): Boolean {
        return matchesSignature(header, len, 0, GIF87A_SIGNATURE) ||
            matchesSignature(header, len, 0, GIF89A_SIGNATURE)
    }

    private fun isWebpHeader(header: ByteArray, len: Int): Boolean {
        return matchesSignature(header, len, 0, RIFF_SIGNATURE) &&
            matchesSignature(header, len, 8, WEBP_SIGNATURE)
    }

    private fun isAvifHeader(header: ByteArray, len: Int): Boolean {
        if (len < 12 || !matchesSignature(header, len, 4, FTYP_SIGNATURE)) return false
        if (isAvifBrandAt(header, len, 8)) return true
        var offset = 16
        while (offset + 4 <= len) {
            if (isAvifBrandAt(header, len, offset)) return true
            offset += 4
        }
        return false
    }

    private fun isAvifBrandAt(header: ByteArray, len: Int, offset: Int): Boolean {
        return matchesSignature(header, len, offset, AVIF_BRAND) ||
            matchesSignature(header, len, offset, AVIS_BRAND)
    }

    private fun matchesSignature(
        header: ByteArray,
        len: Int,
        offset: Int,
        signature: ByteArray,
    ): Boolean {
        if (offset + signature.size > len) return false
        for (i in signature.indices) {
            if (header[offset + i] != signature[i]) return false
        }
        return true
    }

    private fun findDigitRunEnd(text: String, start: Int): Int {
        var idx = start
        while (idx < text.length && text[idx].isDigit()) {
            idx++
        }
        return idx
    }

    private fun skipLeadingZeros(text: String, start: Int, end: Int): Int {
        var idx = start
        while (idx < end && text[idx] == '0') {
            idx++
        }
        return idx
    }

    private fun compareNumericRuns(
        a: String,
        startA: Int,
        endA: Int,
        b: String,
        startB: Int,
        endB: Int,
    ): Int {
        val sigA = skipLeadingZeros(a, startA, endA)
        val sigB = skipLeadingZeros(b, startB, endB)
        val sigLenA = endA - sigA
        val sigLenB = endB - sigB
        if (sigLenA != sigLenB) return sigLenA - sigLenB

        for (k in 0 until sigLenA) {
            val diff = a[sigA + k] - b[sigB + k]
            if (diff != 0) return diff
        }
        return 0
    }
}
