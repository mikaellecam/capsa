package app.capsa.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupMergeTest {

    @get:Rule
    val temp = TemporaryFolder()

    private data class Row(val id: String, val updatedAt: Long, val deletedAt: Long? = null)

    private fun restore(backup: Row, local: Row?): List<Row> =
        rowsToRestore(listOf(backup), listOfNotNull(local), Row::id, Row::updatedAt, Row::deletedAt)

    @Test
    fun `keeps whichever row is newer`() {
        val row = Row("a", updatedAt = 100)
        assertEquals(emptyList<Row>(), restore(row, local = Row("a", updatedAt = 200)))
        assertEquals(emptyList<Row>(), restore(row, local = row))
        assertEquals(listOf(row), restore(row, local = Row("a", updatedAt = 50)))
        assertEquals(listOf(row), restore(row, local = null))
    }

    @Test
    fun `brings back deleted rows but never deletes`() {
        val row = Row("a", updatedAt = 100)
        assertEquals(listOf(row), restore(row, local = Row("a", updatedAt = 200, deletedAt = 200)))
        val deletedInBackup = Row("a", updatedAt = 300, deletedAt = 300)
        assertEquals(emptyList<Row>(), restore(deletedInBackup, local = row))
        assertEquals(emptyList<Row>(), restore(deletedInBackup, local = null))
    }

    @Test
    fun `finds files by name only inside the owned folder`() {
        val library = temp.newFolder("library")
        val book = File(library, "book.epub").apply { writeText("x") }
        temp.newFile("secret.db")

        val pathFromOtherVariant = "/data/user/0/app.capsa.staging/files/library/book.epub"
        assertEquals(book.absolutePath, locateOwnedFile(library, pathFromOtherVariant))
        val unusable = listOf("${library.path}/gone.epub", "${library.path}/../secret.db", "..", "", null)
        for (path in unusable) assertNull(path, locateOwnedFile(library, path))
    }
}
