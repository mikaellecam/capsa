package app.capsa.feature.reader.book

import app.capsa.core.model.Chapter
import app.capsa.core.model.buildPageLocator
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
        BookReaderPersistence.chapterAtPosition(this, page, total, buildLocatorJson(index + 1, 0f), now)

    private fun resume(chapters: List<Chapter>, requested: Int = -1, units: Int = chapters.size, pdf: Boolean = false) =
        resolveInitialBookResume(requested, chapters, work = null, totalUnits = units, isPdf = pdf)
            .let { it.chapterIndex to it.pageOffset }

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
        val shared = pdf.map { it.copy(progressLocator = buildPageLocator(page = 41, pageCount = 300)) }
        assertEquals("the format shared by every device", 41 to 0, resume(shared, units = 300, pdf = true))
    }

    @Test
    fun `a saved position is used instead of the page number, and older places still open by page`() {
        val href = "OEBPS/a \"b\".xhtml"
        val locator = buildEpubLocator(href, spineIndex = 0, inChapter = 0.123456789012, overall = 0.1f)
        val saved = BookReaderPersistence.chapterAtPosition(chapter(0), 4, 10, locator, now = 1)
        val old = chapter(0).openedAt(0, page = 4, now = 1)
        fun open(chapter: Chapter) =
            resolveInitialBookResume(-1, listOf(chapter), work = null, totalUnits = 1, isPdf = false)

        assertEquals(BookResume(0, 3, 0.123456789012), open(saved))
        assertEquals(BookResume(0, 3, null), open(old))
        listOf("page:3/20", "", "{", "[]", """{"href":"a","spineIndex":1}""", """{"v":2,"inChapter":7}""").forEach {
            assertEquals(it, null, chapter(0).copy(progressLocator = it).savedPosition())
        }
    }
}
