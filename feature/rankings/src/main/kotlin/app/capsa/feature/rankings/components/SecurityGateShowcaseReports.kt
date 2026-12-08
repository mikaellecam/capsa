package app.capsa.feature.rankings.components

import app.capsa.core.model.FileFormat
import app.capsa.core.model.FindingSeverity
import app.capsa.core.model.SecurityFinding
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus

internal data class SecurityGateShowcaseReports(
    val checking: SecurityReport,
    val verified: SecurityReport,
    val sanitized: SecurityReport,
    val rejected: SecurityReport,
)

internal fun buildShowcaseSecurityReports(): SecurityGateShowcaseReports =
    SecurityGateShowcaseReports(
        checking = SecurityReport(
            fileName = "Vagabond_Vol17_Ch143.cbz",
            detectedFormat = FileFormat.CBZ,
            status = SecurityStatus.CHECKING,
            headline = "Inspecting archive magic bytes & bounds...",
            summary = "Verifying ZIP headers, image allowlist, and anti-Zip-Bomb " +
                "compression ratios locally.",
            findings = emptyList(),
            durationMs = 0L,
        ),
        verified = SecurityReport(
            fileName = "Red_Rising_Pierce_Brown.epub",
            detectedFormat = FileFormat.EPUB,
            status = SecurityStatus.VERIFIED,
            headline = "Verified clean · Ready to read",
            summary = "Valid EPUB 3 archive · 0 scripts · 0 external trackers · " +
                "38 verified XHTML chapters.",
            findings = listOf(
                SecurityFinding(
                    code = "MAGIC_EPUB",
                    title = "Valid EPUB container signature",
                    detail = "PK\\x03\\x04 header and uncompressed " +
                        "mimetype=application/epub+zip verified.",
                    severity = FindingSeverity.INFO,
                ),
                SecurityFinding(
                    code = "ZIP_BOUNDS_OK",
                    title = "Archive bounds within safe limits",
                    detail = "46 entries · 2.4 MB uncompressed · 2.1:1 ratio.",
                    severity = FindingSeverity.INFO,
                ),
            ),
            durationMs = 14L,
        ),
        sanitized = SecurityReport(
            fileName = "Dune_Frank_Herbert.epub",
            detectedFormat = FileFormat.EPUB,
            status = SecurityStatus.SANITIZED,
            headline = "Sanitized · 3 unsafe elements stripped",
            summary = "Removed 1 embedded <script> block and neutralized 2 remote " +
                "tracking pixels before saving.",
            findings = listOf(
                SecurityFinding(
                    code = "EPUB_SCRIPT_STRIPPED",
                    title = "Stripped inline <script> tag",
                    detail = "OEBPS/Text/chapter01.xhtml: removed <script> block " +
                        "and onload event attribute.",
                    severity = FindingSeverity.SANITIZED,
                ),
                SecurityFinding(
                    code = "EPUB_TRACKER_BLOCKED",
                    title = "Blocked remote 1x1 tracking pixel",
                    detail = "OEBPS/Text/colophon.xhtml: stripped remote " +
                        "<img src=\"https://analytics.example/p.gif\">.",
                    severity = FindingSeverity.SANITIZED,
                ),
                SecurityFinding(
                    code = "EPUB_IFRAME_STRIPPED",
                    title = "Removed embedded <iframe>",
                    detail = "OEBPS/Text/appendix.xhtml: stripped external frame " +
                        "referencing remote host.",
                    severity = FindingSeverity.SANITIZED,
                ),
            ),
            durationMs = 28L,
        ),
        rejected = SecurityReport(
            fileName = "Free_Manga_Reader_Patch.epub",
            detectedFormat = null,
            status = SecurityStatus.REJECTED,
            headline = "Blocked · Disguised Android APK",
            summary = "Archive contains AndroidManifest.xml and classes.dex despite " +
                ".epub extension. Quarantined before touching library storage.",
            findings = listOf(
                SecurityFinding(
                    code = "DISGUISED_APK",
                    title = "Android executable payload detected",
                    detail = "Found AndroidManifest.xml + classes.dex inside ZIP " +
                        "archive masquerading as EPUB.",
                    severity = FindingSeverity.BLOCKED,
                ),
                SecurityFinding(
                    code = "QUARANTINE_ENFORCED",
                    title = "Import aborted before disk write",
                    detail = "Zero bytes copied into Capsa vault; temporary cache file shredded.",
                    severity = FindingSeverity.BLOCKED,
                ),
            ),
            durationMs = 6L,
        ),
    )
