package app.capsa.feature.reader.book

import app.capsa.core.model.Chapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumePositionTest {

    private fun chapter(index: Int, pages: Int = 10) = Chapter(
        id = "c$index",
        workId = "w",
        sourceId = "s",
        number = index + 1f,
        title = "Chapter ${index + 1}",
        pageCount = pages,
        updatedAt = 0L,
    )

    private fun Chapter.openedAt(index: Int, page: Int, now: Long, total: Int = pageCount) =
        BookReaderPersistence.chapterAtPosition(this, index, page, total, progress = 0f, now = now)

    private fun resume(chapters: List<Chapter>, requested: Int = -1, units: Int = chapters.size, pdf: Boolean = false) =
        resolveInitialBookResume(requested, chapters, work = null, totalUnits = units, isPdf = pdf)

    @Test
    fun `rereading an earlier finished chapter reopens there, not at the first unfinished one`() {
        val chapters = List(50) { chapter(it).openedAt(it, page = 10, now = it.toLong()) }.toMutableList()
        chapters[45] = chapter(45).openedAt(45, page = 3, now = 100)
        chapters[1] = chapters[1].openedAt(1, page = 4, now = 200)

        assertEquals(1 to 3, resume(chapters))
        assertEquals("Continue on the details page", 1 to 3, resume(chapters, requested = 1))
        assertTrue(chapters[1].isRead)
    }

    @Test
    fun `turning back a page is remembered`() {
        val chapters = listOf(chapter(0).openedAt(0, page = 8, now = 1).openedAt(0, page = 5, now = 2))
        assertEquals(0 to 4, resume(chapters))
    }

    @Test
    fun `a book never opened starts at the first unread chapter`() {
        assertEquals(0 to 0, resume(List(3) { chapter(it) }))
        assertEquals(1 to 0, resume(listOf(chapter(0).copy(isRead = true), chapter(1))))
    }

    @Test
    fun `a pdf reopens at its page although it is stored as one chapter`() {
        val pdf = listOf(chapter(0, pages = 300).openedAt(index = 119, page = 120, now = 1))
        assertEquals(119 to 0, resume(pdf, units = 300, pdf = true))
        assertEquals(119 to 0, resume(pdf, requested = 0, units = 300, pdf = true))
    }
}
