package app.capsa.feature.discover.server

import app.capsa.core.model.Chapter
import app.capsa.core.model.FileFormat
import app.capsa.core.model.MediaType
import app.capsa.core.model.SourceType
import app.capsa.source.server.ServerFile
import app.capsa.source.server.ServerPart
import app.capsa.source.server.ServerTitleDetails
import org.junit.Assert.assertEquals
import org.junit.Test

class ServerTitleOpenerTest {
    private val title = ServerTitleDetails(
        id = "t",
        kind = MediaType.MANGA,
        name = "Akira",
        files = listOf(
            ServerFile(id = "f1", name = "v01.cbr", hash = "h1", format = "CBR", pageCount = 90),
            ServerFile(id = "f2", name = "all.cbz", hash = "h2", format = "CBZ", pageCount = 200, isMissing = true),
            ServerFile(id = "f3", name = "Guide.pdf", hash = "h3", format = "PDF"),
        ),
        parts = listOf(
            ServerPart(id = "p1", fileId = "f1", volume = 1f),
            ServerPart(id = "p2", fileId = "f2", volume = 2f, pageCount = 120),
            ServerPart(id = "p3", fileId = "f2", volume = 3f, firstPage = 120, pageCount = 80),
            ServerPart(id = "p4", fileId = "f3"),
        ),
    )

    @Test
    fun `every comic of a title is streamed, whatever its kind`() {
        val sources = title.toSources("w")
        assertEquals(listOf("f1", "f2"), sources.map { it.uriOrRemoteId })
        val kinds = sources.map { it.format to it.sourceType }.toSet()
        assertEquals(setOf(FileFormat.CBZ to SourceType.CAPSA_SERVER), kinds)

        val chapters = title.toChapters("w", known = emptyList(), now = 5)
        assertEquals(listOf("Vol. 1", "Vol. 2", "Vol. 3"), chapters.map { it.title })
        assertEquals(listOf("f1" to 0, "f2" to 0, "f2" to 120), chapters.map { it.sourceId to it.firstPage })
        assertEquals("the file's own count for a part without one", listOf(90, 120, 80), chapters.map { it.pageCount })
    }

    @Test
    fun `opening a title again keeps the place in it`() {
        val first = title.toChapters("w", known = emptyList(), now = 5)
        val read = first.map { if (it.id == "p2") it.copy(currentPage = 40, progressLocator = "here") else it }
        val shorter = title.copy(parts = title.parts.take(2))

        val again = shorter.toChapters("w", read, now = 9).associateBy { it.id }
        assertEquals(40 to "here", again.getValue("p2").let { it.currentPage to it.progressLocator })
        assertEquals("no longer on the server", 9L, again.getValue("p3").deletedAt)
        assertEquals(null, again.getValue("p1").deletedAt)
    }

    @Test
    fun `names from the server are safe to use as files`() {
        assertEquals("Dune.epub", safeFileName("Dune.epub"))
        assertEquals("x.epub", safeFileName("../../x.epub"))
        assertEquals("Book", safeFileName(".."))
        assertEquals("Book.epub", safeFileName("a/.epub"))
        assertEquals("a b.pdf", safeFileName("a\\b.pdf"))
    }

    @Test
    fun `keeps the later of two places`() {
        fun chapter(id: String, page: Int, readAt: Long?, isRead: Boolean = false) = Chapter(
            id = id, workId = "w", sourceId = "f", title = id, currentPage = page, lastReadAt = readAt, isRead = isRead,
        )
        val read = listOf(chapter("a", 5, 100), chapter("b", 6, 100), chapter("c", 0, null), chapter("d", 7, 100))
        val inLibrary = listOf(chapter("a", 1, 50, isRead = true), chapter("b", 2, 200), chapter("c", 3, 10))
        val kept = placesToKeep(read, inLibrary)
        assertEquals(listOf("a" to 5), kept.map { it.id to it.currentPage })
        assertEquals(true, kept.single().isRead)
    }
}
