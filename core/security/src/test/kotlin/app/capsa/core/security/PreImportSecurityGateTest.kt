package app.capsa.core.security

import app.capsa.core.model.FileFormat
import app.capsa.core.model.SecurityStatus
import org.junit.Assert.assertArrayEquals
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
import kotlin.random.Random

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

        val report = gate.verify(fakeEpub)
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

        val report = gate.verify(slipZip)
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

        val report = gate.verify(cleanEpub)
        assertEquals(SecurityStatus.VERIFIED, report.status)
        assertEquals(FileFormat.EPUB, report.detectedFormat)
    }

    @Test
    fun `flags EPUB active content and leaves the file untouched`() {
        val dirtyEpub = tempFolder.newFile("dirty.epub")
        writeEpub(
            dirtyEpub,
            """
            <html><body onload="evil()">
              <p>Readable prose.</p>
              <script>alert('xss')</script>
              <img src="https://tracker.evil.example/pixel.png" />
            </body></html>
            """.trimIndent().toByteArray(),
        )
        val originalBytes = dirtyEpub.readBytes()

        val report = gate.verify(dirtyEpub)
        assertEquals(SecurityStatus.SANITIZED, report.status)
        assertEquals(dirtyEpub.absolutePath, report.outputFilePath)
        assertArrayEquals(originalBytes, dirtyEpub.readBytes())
    }

    @Test
    fun `prose that looks like an event handler is not active content`() {
        val epub = tempFolder.newFile("python.epub")
        writeEpub(epub, "<html><body><pre>retry once = True and only = 5</pre></body></html>".toByteArray())

        assertEquals(SecurityStatus.VERIFIED, gate.verify(epub).status)
    }

    @Test
    fun `rejects archive with duplicate entry names instead of throwing`() {
        val epub = tempFolder.newFile("duplicate.epub")
        writeEpub(epub, "<html><body><script>x()</script></body></html>".toByteArray(), secondEntry = "OEBPS/ch2.xhtml")
        // ZipOutputStream refuses duplicates, so rename the second entry in place (same length).
        val renamed = epub.readBytes().toString(Charsets.ISO_8859_1).replace("OEBPS/ch2.xhtml", "OEBPS/ch1.xhtml")
        epub.writeBytes(renamed.toByteArray(Charsets.ISO_8859_1))

        assertEquals(SecurityStatus.REJECTED, gate.verify(epub).status)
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

    @Test
    fun `refuses comic archives no reader can open`() {
        val rar = tempFolder.newFile("comic.cbr").apply { writeBytes("Rar!\u001A\u0007".toByteArray() + ByteArray(64)) }
        val sevenZip = tempFolder.newFile("comic.cb7").apply {
            writeBytes(byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C) + ByteArray(64))
        }
        for ((file, format) in listOf(rar to FileFormat.CBR, sevenZip to FileFormat.CB7)) {
            val report = gate.verify(file)
            assertEquals(SecurityStatus.REJECTED, report.status)
            assertEquals(format, report.detectedFormat)
            assertTrue(report.summary.contains("Convert this comic to CBZ"))
        }
    }

    @Test
    fun `accepts a zip comic named cbr`() {
        val comic = tempFolder.newFile("mislabelled.cbr")
        ZipOutputStream(FileOutputStream(comic)).use { zos ->
            zos.putNextEntry(ZipEntry("001.jpg"))
            zos.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(32))
            zos.closeEntry()
        }
        val report = gate.verify(comic)
        assertEquals(SecurityStatus.VERIFIED, report.status)
        assertEquals(FileFormat.CBZ, report.detectedFormat)
    }

    @Test
    fun `size cap stops bombs but not large comics`() {
        val smallCapGate = PreImportSecurityGate(SecurityGateLimits(maxTotalUncompressedBytes = 100_000))
        val jpegMagic = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        fun comic(name: String, page: ByteArray) = tempFolder.newFile(name).also { file ->
            ZipOutputStream(FileOutputStream(file)).use { zos ->
                zos.putNextEntry(ZipEntry("001.jpg"))
                zos.write(jpegMagic + page)
                zos.closeEntry()
            }
        }

        val large = smallCapGate.verify(comic("large.cbz", Random(1).nextBytes(300_000)))
        assertEquals(SecurityStatus.VERIFIED, large.status)

        val bomb = smallCapGate.verify(comic("bomb.cbz", ByteArray(300_000)))
        assertEquals(SecurityStatus.REJECTED, bomb.status)
        assertEquals("ZIP_BOMB_SIZE", bomb.findings.single().code)
    }

    private fun writeEpub(file: File, chapter: ByteArray, secondEntry: String? = null) {
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("mimetype"))
            zos.write("application/epub+zip".toByteArray())
            zos.closeEntry()
            for (name in listOfNotNull("OEBPS/ch1.xhtml", secondEntry)) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(chapter)
                zos.closeEntry()
            }
        }
    }
}
