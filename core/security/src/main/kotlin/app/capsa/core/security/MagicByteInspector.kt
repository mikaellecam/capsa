package app.capsa.core.security

import java.io.File
import java.io.FileInputStream
import java.util.Locale

internal object MagicByteInspector {
    private val ELF_MAGIC = byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte())
    private val MZ_MAGIC = byteArrayOf('M'.code.toByte(), 'Z'.code.toByte())
    private val DEX_MAGIC = byteArrayOf('d'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), 0x0A)
    private val ZIP_PREFIX = byteArrayOf(0x50, 0x4B)
    private val ZIP_THIRD_BYTES = setOf(0x03.toByte(), 0x05.toByte(), 0x07.toByte())
    private val PDF_MAGIC = "%PDF-".toByteArray(Charsets.US_ASCII)
    private val RAR_MAGIC = "Rar!".toByteArray(Charsets.US_ASCII)
    private val SEVEN_Z_MAGIC = byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C)
    private val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
    private val GIF_MAGIC = "GIF8".toByteArray(Charsets.US_ASCII)
    private val RIFF_MAGIC = "RIFF".toByteArray(Charsets.US_ASCII)
    private val WEBP_MAGIC = "WEBP".toByteArray(Charsets.US_ASCII)
    private val FTYP_MAGIC = "ftyp".toByteArray(Charsets.US_ASCII)

    fun readHeaderBytes(file: File, count: Int): ByteArray {
        val size = minOf(file.length(), count.toLong()).toInt()
        val out = ByteArray(size)
        FileInputStream(file).use { fis ->
            var offset = 0
            while (offset < size) {
                val read = fis.read(out, offset, size - offset)
                if (read <= 0) break
                offset += read
            }
        }
        return out
    }

    fun detectDisguisedPayload(header: ByteArray): String? {
        if (matchesAt(header, 0, ELF_MAGIC)) return "Disguised Linux/Android ELF binary"
        if (matchesAt(header, 0, MZ_MAGIC)) return "Disguised Windows Executable (.exe)"
        if (matchesAt(header, 0, DEX_MAGIC)) return "Disguised Android DEX bytecode"
        val textPrefix = header.toString(Charsets.UTF_8).trimStart().lowercase(Locale.ROOT)
        if (textPrefix.startsWith("<!doctype html") || textPrefix.startsWith("<html")) {
            return "HTML webpage (not an ebook or archive)"
        }
        return null
    }

    fun isZipMagic(bytes: ByteArray): Boolean =
        bytes.size >= 4 && matchesAt(bytes, 0, ZIP_PREFIX) && bytes[2] in ZIP_THIRD_BYTES

    fun isPdfMagic(bytes: ByteArray): Boolean = matchesAt(bytes, 0, PDF_MAGIC)

    fun isRarMagic(bytes: ByteArray): Boolean = matchesAt(bytes, 0, RAR_MAGIC)

    fun is7zMagic(bytes: ByteArray): Boolean = matchesAt(bytes, 0, SEVEN_Z_MAGIC)

    fun isSupportedImageMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        return isRasterImageMagic(bytes) || isContainerImageMagic(bytes)
    }

    private fun isRasterImageMagic(bytes: ByteArray): Boolean =
        matchesAt(bytes, 0, JPEG_MAGIC) ||
            matchesAt(bytes, 0, PNG_MAGIC) ||
            matchesAt(bytes, 0, GIF_MAGIC)

    private fun isContainerImageMagic(bytes: ByteArray): Boolean =
        isWebpMagic(bytes) || isAvifMagic(bytes)

    private fun isWebpMagic(bytes: ByteArray): Boolean =
        bytes.size >= 12 && matchesAt(bytes, 0, RIFF_MAGIC) && matchesAt(bytes, 8, WEBP_MAGIC)

    private fun isAvifMagic(bytes: ByteArray): Boolean =
        bytes.size >= 12 && matchesAt(bytes, 4, FTYP_MAGIC)

    private fun matchesAt(bytes: ByteArray, offset: Int, signature: ByteArray): Boolean {
        if (bytes.size < offset + signature.size) return false
        for (index in signature.indices) {
            if (bytes[offset + index] != signature[index]) return false
        }
        return true
    }
}
