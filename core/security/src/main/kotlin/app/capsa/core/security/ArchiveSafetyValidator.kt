package app.capsa.core.security

import app.capsa.core.model.SecurityReport
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal class ZipScanSummary {
    var entryCount: Int = 0
    var totalUncompressed: Long = 0L
    var hasEpubMimetype: Boolean = false
    var hasContainerXml: Boolean = false
    var hasAndroidApkMarkers: Boolean = false
    var validImageCount: Int = 0
    var ignoredNonImageCount: Int = 0
    var scriptsStripped: Int = 0
    var trackersBlocked: Int = 0
    var eventHandlersStripped: Int = 0

    val needsSanitization: Boolean
        get() = scriptsStripped > 0 || eventHandlersStripped > 0 || trackersBlocked > 0
}

internal sealed interface ZipScanOutcome {
    data class Scanned(val summary: ZipScanSummary) : ZipScanOutcome
    data class Rejected(val report: SecurityReport) : ZipScanOutcome
}

internal class ArchiveSafetyValidator(
    private val limits: SecurityGateLimits,
) {
    fun scanArchive(inputFile: File, displayName: String, startMs: Long): ZipScanOutcome {
        val state = ZipScanSummary()
        val compressedSize = inputFile.length().coerceAtLeast(1L)
        return try {
            val rejection = ZipInputStream(BufferedInputStream(FileInputStream(inputFile))).use { zis ->
                scanEntries(zis, displayName, compressedSize, startMs, state)
            }
            if (rejection != null) ZipScanOutcome.Rejected(rejection) else ZipScanOutcome.Scanned(state)
        } catch (e: Exception) {
            ZipScanOutcome.Rejected(SecurityReportFactory.corruptZip(displayName, e.message, startMs))
        }
    }

    fun rewriteSanitizedEpub(source: File, destination: File) {
        destination.parentFile?.mkdirs()
        ZipInputStream(BufferedInputStream(FileInputStream(source))).use { zis ->
            ZipOutputStream(BufferedOutputStream(FileOutputStream(destination))).use { zos ->
                val buffer = ByteArray(IO_BUFFER_SIZE)
                var entry = zis.nextEntry
                while (entry != null) {
                    copyZipEntry(zis, zos, entry, buffer)
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
    }

    private fun scanEntries(
        zis: ZipInputStream,
        displayName: String,
        compressedSize: Long,
        startMs: Long,
        state: ZipScanSummary,
    ): SecurityReport? {
        val buffer = ByteArray(IO_BUFFER_SIZE)
        var entry = zis.nextEntry
        while (entry != null) {
            val rejection = inspectEntry(zis, entry, buffer, displayName, compressedSize, startMs, state)
            if (rejection != null) return rejection
            zis.closeEntry()
            entry = zis.nextEntry
        }
        return null
    }

    private fun inspectEntry(
        zis: ZipInputStream,
        entry: ZipEntry,
        buffer: ByteArray,
        displayName: String,
        compressedSize: Long,
        startMs: Long,
        state: ZipScanSummary,
    ): SecurityReport? {
        state.entryCount++
        if (state.entryCount > limits.maxArchiveEntries) {
            return SecurityReportFactory.zipEntryLimit(displayName, limits.maxArchiveEntries, startMs)
        }
        if (isZipSlipPath(entry.name)) {
            return SecurityReportFactory.zipSlip(displayName, entry.name, startMs)
        }

        val lowerEntry = entry.name.lowercase(Locale.ROOT)
        if (isAndroidApkMarker(lowerEntry)) state.hasAndroidApkMarkers = true

        val sampleBytes = readEntrySample(zis, entry, lowerEntry, buffer, state)
            ?: return SecurityReportFactory.zipSizeCap(displayName, limits.maxTotalUncompressedBytes, startMs)

        if (exceedsCompressionRatio(state.totalUncompressed, compressedSize)) {
            return SecurityReportFactory.zipRatioCap(displayName, limits.maxCompressionRatio, startMs)
        }

        classifyEntry(entry.isDirectory, lowerEntry, sampleBytes, state)
        return null
    }

    private fun readEntrySample(
        zis: ZipInputStream,
        entry: ZipEntry,
        lowerEntry: String,
        buffer: ByteArray,
        state: ZipScanSummary,
    ): ByteArray? {
        val entryOut = ByteArrayOutputStream()
        val keepFullMarkup = EpubMarkupSanitizer.isMarkupEntry(lowerEntry) || lowerEntry == "mimetype"
        val captureContent = !entry.isDirectory || keepFullMarkup || lowerEntry == CONTAINER_XML_PATH
        var read = zis.read(buffer)
        while (read > 0) {
            state.totalUncompressed += read
            if (state.totalUncompressed > limits.maxTotalUncompressedBytes) return null
            if (captureContent) appendSampleBytes(entryOut, buffer, read, keepFullMarkup)
            read = zis.read(buffer)
        }
        return entryOut.toByteArray()
    }

    private fun appendSampleBytes(
        entryOut: ByteArrayOutputStream,
        buffer: ByteArray,
        read: Int,
        keepFullMarkup: Boolean,
    ) {
        if (keepFullMarkup) {
            if (entryOut.size() < MAX_MARKUP_SAMPLE_BYTES) entryOut.write(buffer, 0, read)
            return
        }
        if (entryOut.size() < BINARY_HEADER_SAMPLE_BYTES) {
            entryOut.write(buffer, 0, minOf(read, BINARY_HEADER_SAMPLE_BYTES - entryOut.size()))
        }
    }

    private fun classifyEntry(
        isDirectory: Boolean,
        lowerEntry: String,
        sampleBytes: ByteArray,
        state: ZipScanSummary,
    ) {
        if (lowerEntry == "mimetype" && sampleBytes.toString(Charsets.UTF_8).trim() == EPUB_MIMETYPE) {
            state.hasEpubMimetype = true
        }
        if (lowerEntry == CONTAINER_XML_PATH) state.hasContainerXml = true
        if (isDirectory) return

        when {
            EpubMarkupSanitizer.isMarkupEntry(lowerEntry) -> {
                val stats = EpubMarkupSanitizer.inspectAndSanitizeMarkup(sampleBytes.toString(Charsets.UTF_8))
                state.scriptsStripped += stats.scriptsRemoved
                state.eventHandlersStripped += stats.eventHandlersRemoved
                state.trackersBlocked += stats.externalTrackersRemoved
            }
            MagicByteInspector.isSupportedImageMagic(sampleBytes) -> state.validImageCount++
            !isKnownMetadataOrAssetEntry(lowerEntry) -> state.ignoredNonImageCount++
        }
    }

    private fun copyZipEntry(zis: ZipInputStream, zos: ZipOutputStream, entry: ZipEntry, buffer: ByteArray) {
        if (isZipSlipPath(entry.name)) return
        zos.putNextEntry(ZipEntry(entry.name))
        if (!entry.isDirectory) writeEntryContent(zis, zos, entry.name.lowercase(Locale.ROOT), buffer)
        zos.closeEntry()
    }

    private fun writeEntryContent(zis: ZipInputStream, zos: ZipOutputStream, lowerName: String, buffer: ByteArray) {
        if (EpubMarkupSanitizer.isMarkupEntry(lowerName)) {
            val sanitized = EpubMarkupSanitizer.inspectAndSanitizeMarkup(zis.readBytes().toString(Charsets.UTF_8))
            zos.write(sanitized.sanitizedHtml.toByteArray(Charsets.UTF_8))
            return
        }
        var read = zis.read(buffer)
        while (read > 0) {
            zos.write(buffer, 0, read)
            read = zis.read(buffer)
        }
    }

    private fun exceedsCompressionRatio(totalUncompressed: Long, compressedSize: Long): Boolean {
        val ratio = totalUncompressed.toDouble() / compressedSize.toDouble()
        return ratio > limits.maxCompressionRatio && totalUncompressed > RATIO_CHECK_MIN_BYTES
    }

    private fun isAndroidApkMarker(lowerEntry: String): Boolean =
        lowerEntry == "androidmanifest.xml" || lowerEntry == "classes.dex" || lowerEntry.endsWith(".dex")

    private fun isKnownMetadataOrAssetEntry(lowerEntry: String): Boolean =
        lowerEntry == "mimetype" ||
            lowerEntry.endsWith("comicinfo.xml") ||
            KNOWN_ASSET_EXTENSIONS.any { lowerEntry.endsWith(it) }

    companion object {
        private const val IO_BUFFER_SIZE = 16_384
        private const val MAX_MARKUP_SAMPLE_BYTES = 4 * 1024 * 1024
        private const val BINARY_HEADER_SAMPLE_BYTES = 32
        private const val RATIO_CHECK_MIN_BYTES = 10L * 1024L * 1024L
        private const val CONTAINER_XML_PATH = "meta-inf/container.xml"
        private const val EPUB_MIMETYPE = "application/epub+zip"
        private val KNOWN_ASSET_EXTENSIONS = listOf(".opf", ".ncx", ".css", ".ttf", ".otf", ".woff", ".woff2", ".xml")

        fun isZipSlipPath(path: String): Boolean {
            val normalized = path.replace('\\', '/')
            if (normalized.startsWith("/") || normalized.contains(":")) return true
            return normalized.split('/').any { it == ".." }
        }
    }
}
