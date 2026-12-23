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
