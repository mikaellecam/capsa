package app.capsa.core.security

import app.capsa.core.model.FileFormat
import app.capsa.core.model.SecurityReport
import java.io.File
import java.util.Locale

data class SecurityGateLimits(
    val maxArchiveEntries: Int = 10_000,
    val maxTotalUncompressedBytes: Long = 512L * 1024L * 1024L,
    val maxCompressionRatio: Double = 100.0,
)

/**
 * Pre-Import Security Gate (`core:security`)
 *
 * Millisecond-fast local verification pipeline run on every downloaded or imported file:
 * 1. Magic-byte verification (rejects disguised APKs, executables, HTML error pages).
 * 2. Archive safety limits (Zip Slip path traversal, Zip Bomb size/ratio/count caps).
 * 3. Strict image-magic allowlist for comic archives (CBZ).
 * 4. EPUB XHTML sanitization (strips <script>, inline JS handlers, <iframe>/<object>, remote http(s) trackers).
 */
class PreImportSecurityGate(
    limits: SecurityGateLimits = SecurityGateLimits(),
) {
    private val archiveValidator = ArchiveSafetyValidator(limits)

    fun verifyAndSanitize(
        inputFile: File,
        displayName: String = inputFile.name,
        sanitizedOutputFile: File? = null,
    ): SecurityReport {
        val startMs = System.currentTimeMillis()
        if (!inputFile.exists() || !inputFile.isFile || inputFile.length() == 0L) {
            return SecurityReportFactory.rejected(
                fileName = displayName,
                format = null,
                headline = "Blocked · Empty or unreadable file",
                summary = "The selected file is empty or cannot be read.",
                code = "EMPTY_FILE",
                title = "Empty File",
                detail = "File has 0 bytes.",
                startMs = startMs,
            )
        }

        val header = MagicByteInspector.readHeaderBytes(inputFile, HEADER_PROBE_BYTES)
        MagicByteInspector.detectDisguisedPayload(header)?.let { disguiseReason ->
            return SecurityReportFactory.rejected(
                fileName = displayName,
                format = null,
                headline = "Blocked · $disguiseReason",
                summary = "Binary header does not match a valid reading format ($disguiseReason). " +
                    "File was quarantined.",
                code = "DISGUISED_HEADER",
                title = disguiseReason,
                detail = "Magic bytes matched $disguiseReason",
                startMs = startMs,
            )
        }

        val lowerName = displayName.lowercase(Locale.ROOT)
        return when {
            isPdfMagic(header) -> verifyPdf(inputFile, displayName, startMs)
            isZipMagic(header) -> verifyZipBased(inputFile, displayName, lowerName, sanitizedOutputFile, startMs)
            isRarMagic(header) -> SecurityReportFactory.verifiedSimpleArchive(
                inputFile = inputFile,
                displayName = displayName,
                format = FileFormat.CBR,
                title = "Valid CBR header",
                detail = "RAR archive signature confirmed.",
                summary = "Valid RAR comic archive magic bytes verified.",
                startMs = startMs,
            )
            is7zMagic(header) -> SecurityReportFactory.verifiedSimpleArchive(
                inputFile = inputFile,
                displayName = displayName,
                format = FileFormat.CB7,
                title = "Valid CB7 header",
                detail = "7-Zip archive signature confirmed.",
                summary = "Valid 7z comic archive magic bytes verified.",
                startMs = startMs,
            )
            else -> SecurityReportFactory.rejected(
                fileName = displayName,
                format = null,
                headline = "Blocked · Unsupported or invalid file",
                summary = "File header does not match EPUB, CBZ, CBR, CB7, or PDF.",
                code = "UNKNOWN_MAGIC",
                title = "Unknown magic bytes",
                detail = "Unrecognized binary signature.",
                startMs = startMs,
            )
        }
    }

    internal fun inspectAndSanitizeMarkup(html: String): MarkupSanitizationResult =
        EpubMarkupSanitizer.inspectAndSanitizeMarkup(html)

    private fun verifyPdf(inputFile: File, displayName: String, startMs: Long): SecurityReport {
        val probe = MagicByteInspector.readHeaderBytes(inputFile, PDF_PROBE_BYTES).toString(Charsets.ISO_8859_1)
        val hasJs = probe.contains("/JavaScript") || probe.contains("/JS ") || probe.contains("/Launch")
        return SecurityReportFactory.pdfReport(inputFile, displayName, hasJs, startMs)
    }

    private fun verifyZipBased(
        inputFile: File,
        displayName: String,
        lowerName: String,
        sanitizedOutputFile: File?,
        startMs: Long,
    ): SecurityReport {
        val scan = when (val outcome = archiveValidator.scanArchive(inputFile, displayName, startMs)) {
            is ZipScanOutcome.Rejected -> return outcome.report
            is ZipScanOutcome.Scanned -> outcome.summary
        }

        if (scan.hasAndroidApkMarkers) {
            return SecurityReportFactory.rejected(
                fileName = displayName,
                format = null,
                headline = "Blocked · Disguised Android APK",
                summary = "File claimed to be a reading archive but contains Android executable APK entries " +
                    "(AndroidManifest.xml / classes.dex). Deleted automatically.",
                code = "DISGUISED_APK",
                title = "Disguised Android APK",
                detail = "Archive contains AndroidManifest.xml or classes.dex.",
                startMs = startMs,
            )
        }

        val isEpub = scan.hasEpubMimetype || scan.hasContainerXml || lowerName.endsWith(".epub")
        val detectedFormat = if (isEpub) FileFormat.EPUB else FileFormat.CBZ

        if (detectedFormat == FileFormat.CBZ && scan.validImageCount == 0) {
            return SecurityReportFactory.rejected(
                fileName = displayName,
                format = FileFormat.CBZ,
                headline = "Blocked · No valid comic images found",
                summary = "Archive contains no verified JPEG, PNG, WebP, GIF, or AVIF pages.",
                code = "NO_IMAGES",
                title = "Empty comic archive",
                detail = "Zero verified image headers found.",
                startMs = startMs,
            )
        }

        val finalPath = if (isEpub && scan.needsSanitization && sanitizedOutputFile != null) {
            archiveValidator.rewriteSanitizedEpub(inputFile, sanitizedOutputFile)
            sanitizedOutputFile.absolutePath
        } else {
            inputFile.absolutePath
        }

        return SecurityReportFactory.zipArchiveReport(
            displayName = displayName,
            detectedFormat = detectedFormat,
            isEpub = isEpub,
            finalPath = finalPath,
            scan = scan,
            startMs = startMs,
        )
    }

    companion object {
        private const val HEADER_PROBE_BYTES = 64
        private const val PDF_PROBE_BYTES = 262_144

        fun isZipSlipPath(path: String): Boolean = ArchiveSafetyValidator.isZipSlipPath(path)

        fun isZipMagic(b: ByteArray): Boolean = MagicByteInspector.isZipMagic(b)

        fun isPdfMagic(b: ByteArray): Boolean = MagicByteInspector.isPdfMagic(b)

        fun isRarMagic(b: ByteArray): Boolean = MagicByteInspector.isRarMagic(b)

        fun is7zMagic(b: ByteArray): Boolean = MagicByteInspector.is7zMagic(b)

        fun isSupportedImageMagic(b: ByteArray): Boolean = MagicByteInspector.isSupportedImageMagic(b)
    }
}
