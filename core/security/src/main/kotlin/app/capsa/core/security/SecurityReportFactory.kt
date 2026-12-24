package app.capsa.core.security

import app.capsa.core.model.FileFormat
import app.capsa.core.model.FindingSeverity
import app.capsa.core.model.SecurityFinding
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import java.io.File

internal object SecurityReportFactory {
    fun rejected(
        fileName: String,
        format: FileFormat?,
        headline: String,
        summary: String,
        code: String,
        title: String,
        detail: String,
        startMs: Long,
    ): SecurityReport = SecurityReport(
        fileName = fileName,
        detectedFormat = format,
        status = SecurityStatus.REJECTED,
        headline = headline,
        summary = summary,
        findings = listOf(SecurityFinding(code, title, detail, FindingSeverity.BLOCKED)),
        outputFilePath = null,
        durationMs = System.currentTimeMillis() - startMs,
    )

    /** Refused because no reader can open it, not because it is unsafe. */
    /** Imports convert these to CBZ before the gate, so only a scan on its own ends here. */
    fun unsupportedComic(
        fileName: String,
        format: FileFormat,
        archiveType: String,
        startMs: Long,
    ): SecurityReport = rejected(
        fileName = fileName,
        format = format,
        headline = "Not scanned · $format comics are checked on import",
        summary = "Import this comic: Capsa converts it to CBZ and checks the result.",
        code = "UNSUPPORTED_COMIC_ARCHIVE",
        title = "Comic needs converting",
        detail = "$archiveType archive signature found.",
        startMs = startMs,
    )

    fun pdfReport(
        inputFile: File,
        displayName: String,
        hasJs: Boolean,
        startMs: Long,
    ): SecurityReport {
        val findings = buildList {
            add(SecurityFinding("MAGIC_PDF", "Valid PDF header", "%PDF- signature verified.", FindingSeverity.INFO))
            add(
                SecurityFinding(
                    "STATIC_PDF",
                    "Static page rendering active",
                    "Embedded PDF JavaScript & auto-launch actions are disabled.",
                    FindingSeverity.INFO,
                ),
            )
            if (hasJs) {
                add(
                    SecurityFinding(
                        "PDF_JS_NEUTRALIZED",
                        "PDF scripts neutralized",
                        "Detected script/action dictionaries; rendered strictly as static pages.",
                        FindingSeverity.SANITIZED,
                    ),
                )
            }
        }
        return SecurityReport(
            fileName = displayName,
            detectedFormat = FileFormat.PDF,
            status = if (hasJs) SecurityStatus.SANITIZED else SecurityStatus.VERIFIED,
            headline = if (hasJs) "Imported safely · Sanitized" else "Verified clean · Ready to read",
            summary = if (hasJs) {
                "PDF embedded actions disabled; rendered strictly as static pages."
            } else {
                "Valid PDF document · Static rendering enforced · Zero threats detected."
            },
            findings = findings,
            outputFilePath = inputFile.absolutePath,
            durationMs = System.currentTimeMillis() - startMs,
        )
    }

    fun zipArchiveReport(
        displayName: String,
        detectedFormat: FileFormat,
        isEpub: Boolean,
        finalPath: String,
        scan: ZipScanSummary,
        startMs: Long,
    ): SecurityReport = SecurityReport(
        fileName = displayName,
        detectedFormat = detectedFormat,
        status = if (scan.hasActiveContent) SecurityStatus.SANITIZED else SecurityStatus.VERIFIED,
        headline = if (scan.hasActiveContent) "Imported safely · Sanitized" else "Verified clean · Ready to read",
        summary = buildArchiveSummary(detectedFormat, scan),
        findings = buildArchiveFindings(detectedFormat, isEpub, scan),
        outputFilePath = finalPath,
        durationMs = System.currentTimeMillis() - startMs,
    )

    private fun buildArchiveFindings(
        detectedFormat: FileFormat,
        isEpub: Boolean,
        scan: ZipScanSummary,
    ): List<SecurityFinding> = buildList {
        if (scan.scriptsFound > 0) {
            add(
                SecurityFinding(
                    "EPUB_SCRIPT_STRIPPED",
                    "Embedded scripts blocked",
                    "${scan.scriptsFound} embedded <script>/<iframe>/<object> tag(s) never run while reading.",
                    FindingSeverity.SANITIZED,
                ),
            )
        }
        if (scan.eventHandlersFound > 0) {
            add(
                SecurityFinding(
                    "EPUB_INLINE_JS_STRIPPED",
                    "Inline JS event handlers blocked",
                    "${scan.eventHandlersFound} inline JS attribute(s) (onload/onerror/onclick) " +
                        "never run while reading.",
                    FindingSeverity.SANITIZED,
                ),
            )
        }
        if (scan.trackersFound > 0) {
            add(
                SecurityFinding(
                    "EPUB_TRACKERS_BLOCKED",
                    "External trackers blocked",
                    "${scan.trackersFound} remote http(s):// tracking pixel " +
                        "or external resource link(s) never load while reading.",
                    FindingSeverity.SANITIZED,
                ),
            )
        }
        if (detectedFormat == FileFormat.CBZ && scan.ignoredNonImageCount > 0) {
            add(
                SecurityFinding(
                    "CBZ_STRICT_ALLOWLIST",
                    "Strict image allowlist applied",
                    "Ignored ${scan.ignoredNonImageCount} non-image file(s) inside comic archive.",
                    FindingSeverity.INFO,
                ),
            )
        }
        if (isEpub) {
            add(
                SecurityFinding(
                    "CSP_ENFORCED",
                    "Network-isolated CSP active",
                    "EPUB reader enforces default-src 'self' with zero network access.",
                    FindingSeverity.INFO,
                ),
            )
        }
    }

    private fun buildArchiveSummary(detectedFormat: FileFormat, scan: ZipScanSummary): String {
        if (scan.hasActiveContent) {
            val totalScripts = scan.scriptsFound + scan.eventHandlersFound
            val parts = buildList {
                if (scan.trackersFound > 0) add("${scan.trackersFound} external tracker(s)")
                if (totalScripts > 0) add("$totalScripts embedded script(s)")
            }
            return "Blocks " + parts.joinToString(" and ") + " while reading. Your file is unchanged."
        }
        return when (detectedFormat) {
            FileFormat.EPUB -> "Valid EPUB archive · 0 scripts · 0 external trackers."
            FileFormat.CBZ -> "Valid CBZ comic archive · ${scan.validImageCount} verified image page(s)."
            else -> "Archive passed all integrity checks."
        }
    }

    fun corruptZip(fileName: String, message: String?, startMs: Long): SecurityReport = rejected(
        fileName = fileName,
        format = null,
        headline = "Blocked · Corrupted archive",
        summary = "Could not safely inspect archive structure: ${message ?: "invalid ZIP stream"}.",
        code = "CORRUPT_ZIP",
        title = "Archive read failure",
        detail = message ?: "Corrupted ZIP",
        startMs = startMs,
    )

    fun zipEntryLimit(fileName: String, maxEntries: Int, startMs: Long): SecurityReport = rejected(
        fileName = fileName,
        format = null,
        headline = "Blocked · Archive exceeds entry limit",
        summary = "Archive contains more than $maxEntries entries (possible Zip Bomb).",
        code = "ZIP_BOMB_ENTRIES",
        title = "Too many archive entries",
        detail = "Exceeded $maxEntries files.",
        startMs = startMs,
    )

    fun zipSlip(fileName: String, entryName: String, startMs: Long): SecurityReport = rejected(
        fileName = fileName,
        format = null,
        headline = "Blocked · Zip Slip path traversal",
        summary = "Malicious archive path detected: '$entryName'. Temporary file deleted.",
        code = "ZIP_SLIP",
        title = "Path traversal blocked",
        detail = "Unsafe path: $entryName",
        startMs = startMs,
    )

    fun zipSizeCap(fileName: String, maxBytes: Long, startMs: Long): SecurityReport = rejected(
        fileName = fileName,
        format = null,
        headline = "Blocked · Zip Bomb size limit exceeded",
        summary = "Archive uncompressed size exceeds safety cap (${maxBytes / (1024L * 1024L)} MB).",
        code = "ZIP_BOMB_SIZE",
        title = "Uncompressed size cap exceeded",
        detail = "Exceeded safety size threshold.",
        startMs = startMs,
    )

    fun zipRatioCap(fileName: String, maxRatio: Double, startMs: Long): SecurityReport = rejected(
        fileName = fileName,
        format = null,
        headline = "Blocked · Suspicious compression ratio",
        summary = "Archive compression ratio exceeded safety limit (${maxRatio.toInt()}x).",
        code = "ZIP_BOMB_RATIO",
        title = "Zip Bomb ratio detected",
        detail = "Ratio exceeded ${maxRatio}x.",
        startMs = startMs,
    )
}
