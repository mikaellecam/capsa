package app.capsa.source.local

import app.capsa.core.model.FileFormat
import app.capsa.core.model.SourceType
import app.capsa.core.model.WorkSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LibraryFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun file(path: String, content: String = path): File =
        File(temp.root, path).apply {
            parentFile?.mkdirs()
            writeText(content)
        }

    private fun source(id: String, stored: File?): WorkSource = WorkSource(
        id = id,
        workId = "work-$id",
        sourceType = SourceType.LOCAL_FILE,
        displayName = id,
        uriOrRemoteId = "",
        format = FileFormat.EPUB,
        localCachePath = stored?.path,
    )

    @Test
    fun `finds only a stored file with the same bytes`() {
        val incoming = file("staging/in.tmp", "same bytes")
        val sameLength = source("a", file("library/a.epub", "diff bytes"))
        val missing = source("b", File(temp.root, "library/gone.epub"))
        val identical = source("c", file("library/c.epub", "same bytes"))

        assertEquals("c", LibraryFiles.findIdentical(incoming, listOf(sameLength, missing, identical))?.id)
        assertNull(LibraryFiles.findIdentical(incoming, listOf(sameLength, missing, source("d", null))))
    }

    @Test
    fun `compares files longer than one chunk to the end`() {
        val content = "x".repeat(150_000)
        val stored = file("library/big.epub", content)
        val lastByteDiffers = file("staging/other.tmp", content.dropLast(1) + "y")

        assertNull(LibraryFiles.findIdentical(lastByteDiffers, listOf(source("big", stored))))
        val same = file("staging/same.tmp", content)
        assertEquals("big", LibraryFiles.findIdentical(same, listOf(source("big", stored)))?.id)
    }

    @Test
    fun `hashes a stored file, and nothing when it is gone`() {
        // The published SHA-256 test value for "abc".
        val abc = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertEquals(abc, LibraryFiles.hashOfOriginal(source("a", file("library/a.epub", "abc"))))
        assertNull(LibraryFiles.hashOfOriginal(source("b", File(temp.root, "library/gone.epub"))))
        assertNull(LibraryFiles.hashOfOriginal(source("c", null)))
    }

    @Test
    fun `gives no hash to a comic converted from another archive`() {
        val image = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val converted = file("library/converted.cbz")
        CbzRepacker(converted, maxEntries = 10, maxBytes = 1_000).use { it.add("1.jpg", image.inputStream()) }
        val original = file("library/original.cbz")
        ZipOutputStream(original.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("1.jpg"))
            zip.write(image)
        }

        val home = TimeZone.getDefault()
        try {
            listOf("Pacific/Kiritimati", "Etc/GMT+12").forEach { zone ->
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                val source = source("a", converted).copy(format = FileFormat.CBZ)
                assertNull(LibraryFiles.hashOfOriginal(source))
            }
        } finally {
            TimeZone.setDefault(home)
        }
        val source = source("b", original).copy(format = FileFormat.CBZ)
        assertEquals(LibraryFiles.sha256(original), LibraryFiles.hashOfOriginal(source))
    }

    @Test
    fun `deletes removed files but never live or foreign ones`() {
        val library = File(temp.root, "library")
        val removed = file("library/removed.epub")
        val live = file("library/live.epub")
        val nested = file("library/sub/nested.epub")
        val foreign = file("databases/capsa.db")

        LibraryFiles.deleteRemoved(
            removedPaths = listOf(
                removed.path,
                "${library.path}/../library/live.epub",
                "${library.path}/../databases/capsa.db",
                nested.path,
                foreign.path,
                library.path,
            ),
            livePaths = listOf(live.path),
            ownedDirs = listOf(library),
        )

        assertFalse(removed.exists())
        assertTrue(live.exists())
        assertTrue(nested.exists())
        assertTrue(foreign.exists())
    }
}
