package app.capsa.core.security

import app.capsa.core.model.FileFormat
import app.capsa.core.model.SecurityStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PreImportSecurityGateTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val gate = PreImportSecurityGate()

    @Test
    fun `rejects disguised Android APK renamed to epub`() {
        val fakeEpub = tempFolder.newFile("malicious-book.epub")
        ZipOutputStream(FileOutputStream(fakeEpub)).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zos.write("manifest".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("classes.dex"))
            zos.write("dex".toByteArray())
            zos.closeEntry()
        }

        val report = gate.verifyAndSanitize(fakeEpub)
        assertEquals(SecurityStatus.REJECTED, report.status)
        assertTrue(report.headline.contains("APK", ignoreCase = true))
    }

    @Test
    fun `rejects Zip Slip traversal entry`() {
        val slipZip = tempFolder.newFile("evil.cbz")
        ZipOutputStream(FileOutputStream(slipZip)).use { zos ->
            zos.putNextEntry(ZipEntry("../../etc/passwd"))
            zos.write("boom".toByteArray())
            zos.closeEntry()
        }

        val report = gate.verifyAndSanitize(slipZip)
        assertEquals(SecurityStatus.REJECTED, report.status)
        assertTrue(report.headline.contains("Zip Slip", ignoreCase = true))
    }

    @Test
    fun `verifies clean EPUB archive`() {
        val cleanEpub = tempFolder.newFile("clean.epub")
        ZipOutputStream(FileOutputStream(cleanEpub)).use { zos ->
            zos.putNextEntry(ZipEntry("mimetype"))
            zos.write("application/epub+zip".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("OEBPS/ch1.xhtml"))
            zos.write("<html><body><h1>Chapter 1</h1><p>Hello Capsa.</p></body></html>".toByteArray())
            zos.closeEntry()
        }

        val report = gate.verifyAndSanitize(cleanEpub)
        assertEquals(SecurityStatus.VERIFIED, report.status)
        assertEquals(FileFormat.EPUB, report.detectedFormat)
    }

    @Test
    fun `sanitizes EPUB embedded scripts and remote tracking pixels`() {
        val dirtyEpub = tempFolder.newFile("dirty.epub")
        val cleanedOut = File(tempFolder.root, "dirty-cleaned.epub")
        ZipOutputStream(FileOutputStream(dirtyEpub)).use { zos ->
            zos.putNextEntry(ZipEntry("mimetype"))
            zos.write("application/epub+zip".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("OEBPS/ch1.xhtml"))
            zos.write(
                """
                <html><body onload="evil()">
                  <p>Readable prose.</p>
                  <script>alert('xss')</script>
                  <img src="https://tracker.evil.example/pixel.png" />
                </body></html>
                """.trimIndent().toByteArray(),
            )
            zos.closeEntry()
        }

        val report = gate.verifyAndSanitize(dirtyEpub, sanitizedOutputFile = cleanedOut)
        assertEquals(SecurityStatus.SANITIZED, report.status)
        assertTrue(cleanedOut.exists())

        // Re-verify the sanitized output is now clean!
        val recheck = gate.verifyAndSanitize(cleanedOut)
        assertEquals(SecurityStatus.VERIFIED, recheck.status)
    }

    @Test
    fun `blocks private LAN SSRF hosts and ad trackers`() {
        assertTrue(BrowserSecurityGuard.isPrivateOrLoopbackHost("127.0.0.1"))
        assertTrue(BrowserSecurityGuard.isPrivateOrLoopbackHost("192.168.1.50"))
        assertTrue(BrowserSecurityGuard.isPrivateOrLoopbackHost("10.0.0.1"))
        assertFalse(BrowserSecurityGuard.isPrivateOrLoopbackHost("standardebooks.org"))
        assertTrue(
            BrowserSecurityGuard.isAdOrTrackerUrl(
                "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
            ),
        )
        assertTrue(BrowserSecurityGuard.isBlockedNavigationUrl("https://shady.site/reader-update.apk"))
        val epubUrl = "https://standardebooks.org/ebooks/marcus-aurelius/" +
            "meditations/downloads/meditations.epub"
        assertTrue(BrowserSecurityGuard.isInterceptableReadingDownload(epubUrl))
    }
}
