package app.capsa.feature.discover

import android.webkit.URLUtil
import app.capsa.core.model.FindingSeverity
import app.capsa.core.model.SecurityFinding
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

internal const val DEFAULT_START_URL = "https://standardebooks.org/ebooks"
internal const val MAX_BROWSER_DOWNLOAD_BYTES = 250L * 1024L * 1024L

internal val BrowserQuickLinks = listOf(
    "Standard Ebooks" to "https://standardebooks.org/ebooks",
    "Gutenberg" to "https://www.gutenberg.org/ebooks/",
    "Open Library" to "https://openlibrary.org/",
    "Internet Archive" to "https://archive.org/details/texts",
)

private val ReadingMimeTokens = listOf("epub", "pdf", "comicbook", "cbz")
private val ReadingDispositionExtensions = listOf(".epub", ".cbz", ".cbr", ".cb7", ".pdf")

internal fun checkingDownloadReport(fileName: String): SecurityReport = SecurityReport(
    fileName = fileName,
    detectedFormat = null,
    status = SecurityStatus.CHECKING,
    headline = "Scanning via Pre-Import Security Gate…",
    summary = "Downloading to isolated staging area for magic-byte & archive verification.",
)

internal fun unsupportedDownloadReport(
    fileName: String,
    mimeType: String?,
): SecurityReport = SecurityReport(
    fileName = fileName,
    detectedFormat = null,
    status = SecurityStatus.REJECTED,
    headline = "Blocked · Non-reading download",
    summary = "Capsa Smart Browser only imports verified EPUB, CBZ, " +
        "CBR, CB7, and PDF files.",
    findings = listOf(
        SecurityFinding(
            code = "UNSUPPORTED_DOWNLOAD",
            title = "Download prevented",
            detail = "MIME: ${mimeType ?: "unknown"}",
            severity = FindingSeverity.BLOCKED,
        ),
    ),
)

internal fun buildHttpErrorToast(
    fileName: String,
    httpCode: Int,
    startMs: Long,
): BrowserImportToast = BrowserImportToast(
    report = SecurityReport(
        fileName = fileName,
        detectedFormat = null,
        status = SecurityStatus.REJECTED,
        headline = "Download failed · HTTP $httpCode",
        summary = "Server returned HTTP $httpCode while downloading $fileName.",
        findings = listOf(
            SecurityFinding(
                code = "HTTP_ERROR",
                title = "Download error",
                detail = "HTTP status $httpCode",
                severity = FindingSeverity.BLOCKED,
            ),
        ),
        durationMs = System.currentTimeMillis() - startMs,
    ),
)

internal fun buildAbortedToast(
    fileName: String,
    message: String?,
    startMs: Long,
): BrowserImportToast = BrowserImportToast(
    report = SecurityReport(
        fileName = fileName,
        detectedFormat = null,
        status = SecurityStatus.REJECTED,
        headline = "Blocked · Download or scan error",
        summary = message ?: "Could not safely download and verify file.",
        findings = listOf(
            SecurityFinding(
                code = "DOWNLOAD_ABORTED",
                title = "Transfer aborted",
                detail = message ?: "Unexpected network or I/O failure.",
                severity = FindingSeverity.BLOCKED,
            ),
        ),
        durationMs = System.currentTimeMillis() - startMs,
    ),
)

internal fun blockedUrlSecurityReport(url: String): SecurityReport = SecurityReport(
    fileName = url.take(80),
    detectedFormat = null,
    status = SecurityStatus.REJECTED,
    headline = "Blocked · Unsafe APK or redirect",
    summary = "BrowserSecurityGuard prevented an Android APK download or external intent redirect.",
    findings = listOf(
        SecurityFinding(
            code = "BROWSER_GUARD_BLOCKED",
            title = "Dangerous URL blocked",
            detail = url.take(140),
            severity = FindingSeverity.BLOCKED,
        ),
    ),
)

internal fun normalizeBrowserUrl(input: String): String {
    val trimmed = input.trim()
    if (trimmed.isBlank()) return DEFAULT_START_URL
    if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    ) {
        return trimmed
    }
    if (trimmed.contains('.') && !trimmed.contains(' ')) {
        return "https://$trimmed"
    }
    val encoded = URLEncoder.encode(trimmed, "UTF-8")
    return "https://standardebooks.org/ebooks?query=$encoded"
}

internal fun resolveDownloadFileName(
    url: String,
    contentDisposition: String?,
    mimeType: String?,
): String {
    val guessed = runCatching {
        URLUtil.guessFileName(url, contentDisposition, mimeType)
    }.getOrNull()?.takeIf { it.isNotBlank() && it != "downloadfile.bin" }
    if (guessed != null) return guessed

    val fromPath = runCatching {
        URI(url).path?.substringAfterLast('/')
    }.getOrNull()?.takeIf { it.isNotBlank() }
    return fromPath ?: "imported_book.epub"
}

internal fun isReadingMimeOrDisposition(
    contentDisposition: String?,
    mimeType: String?,
): Boolean {
    val lowerMime = mimeType?.lowercase(Locale.ROOT).orEmpty()
    val lowerDisp = contentDisposition?.lowercase(Locale.ROOT).orEmpty()
    return ReadingMimeTokens.any { lowerMime.contains(it) } ||
        ReadingDispositionExtensions.any { lowerDisp.contains(it) }
}
