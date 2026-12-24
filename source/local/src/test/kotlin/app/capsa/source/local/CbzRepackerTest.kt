package app.capsa.source.local

import app.capsa.core.model.SecurityStatus
import app.capsa.core.security.PreImportSecurityGate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile

class CbzRepackerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val jpegMagic = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
    private val page = jpegMagic + ByteArray(50_000) { 7 }

    private fun repack(
        vararg entries: Pair<String, ByteArray>,
        maxEntries: Int = 100,
        maxBytes: Long = 1_000_000,
    ): File {
        val file = folder.newFile()
        CbzRepacker(file, maxEntries, maxBytes).use { cbz ->
            entries.forEach { (name, data) -> cbz.add(name, data.inputStream()) }
        }
        return file
    }

    @Test
    fun `keeps pages and comic details, and passes the gate`() {
        val file = repack(
            "Vol 1\\001.jpg" to page,
            "Vol 1/ComicInfo.xml" to "<ComicInfo/>".toByteArray(),
            "Vol 1/run.exe" to "MZ".toByteArray(),
            "empty.jpg" to ByteArray(0),
        )
        ZipFile(file).use { zip ->
            assertEquals(listOf("Vol 1/001.jpg", "Vol 1/ComicInfo.xml"), zip.entries().toList().map { it.name })
            assertArrayEquals(page, zip.getInputStream(zip.getEntry("Vol 1/001.jpg")).readBytes())
        }
        assertEquals(SecurityStatus.VERIFIED, PreImportSecurityGate().verify(file, "comic.cbr").status)
    }

    @Test
    fun `the same comic always gives the same file`() {
        val first = repack("1.jpg" to page)
        Thread.sleep(5)
        assertArrayEquals(first.readBytes(), repack("1.jpg" to page).readBytes())
    }

    @Test
    fun `stops at the limits, counting entries it drops`() {
        assertThrows(OversizedComicException::class.java) {
            repack("a.txt" to page, "b.txt" to page, maxBytes = 60_000)
        }
        assertThrows(OversizedComicException::class.java) {
            repack("1.jpg" to page, "2.jpg" to page, maxEntries = 1)
        }
    }

    @Test
    fun `a path that escapes the archive is still refused`() {
        val report = PreImportSecurityGate().verify(repack("../../evil.jpg" to page), "comic.cbr")
        assertEquals(SecurityStatus.REJECTED, report.status)
    }
}
