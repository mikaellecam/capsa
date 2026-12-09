package app.capsa.feature.reader.book

import app.capsa.core.model.Chapter
import app.capsa.core.model.ReaderStatusBarConfig
import app.capsa.core.model.ReaderStatusBarItem
import app.capsa.core.model.ReaderStatusBarSlot
import app.capsa.feature.reader.book.components.ReaderStatusBarData
import app.capsa.feature.reader.book.components.ReaderStatusBarFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderStatusBarFormatterTest {

    private val data = ReaderStatusBarData(
        bookTitle = "Iron Gold",
        chapterTitle = "The Fall of Mercury",
        chapterNumber = 7,
        totalChapters = 80,
        chapterPage = 3,
        chapterTotalPages = 10,
        bookPage = 24,
        bookTotalPages = 1027,
        isPdf = false,
        clockLabel = "20:30",
        batteryPercent = 88,
    )

    @Test
    fun `formats all status bar metrics accurately`() {
        val fmt = { item: ReaderStatusBarItem -> ReaderStatusBarFormatter.formatItem(item, data) }
        assertEquals("Page 24 of 1027", fmt(ReaderStatusBarItem.BOOK_PAGE_OF_TOTAL))
        assertEquals("24/1027", fmt(ReaderStatusBarItem.BOOK_PAGE_COMPACT))
        assertEquals("1003 left in book", fmt(ReaderStatusBarItem.BOOK_PAGES_LEFT))
        assertEquals("2%", fmt(ReaderStatusBarItem.BOOK_PERCENT))
        assertEquals("Page 3 of 10", fmt(ReaderStatusBarItem.CHAPTER_PAGE_OF_TOTAL))
        assertEquals("3/10", fmt(ReaderStatusBarItem.CHAPTER_PAGE_COMPACT))
        assertEquals("7 left in ch.", fmt(ReaderStatusBarItem.CHAPTER_PAGES_LEFT))
        assertEquals("30%", fmt(ReaderStatusBarItem.CHAPTER_PERCENT))
        assertEquals("Ch. 7/80", fmt(ReaderStatusBarItem.CHAPTER_NUMBER))
        assertEquals("The Fall of Mercury", fmt(ReaderStatusBarItem.CHAPTER_TITLE))
        assertEquals("Iron Gold", fmt(ReaderStatusBarItem.BOOK_TITLE))
        assertEquals("20:30", fmt(ReaderStatusBarItem.CLOCK))
        assertEquals("88%", fmt(ReaderStatusBarItem.BATTERY))
    }

    @Test
    fun `handles last page of chapter and end of book cleanly`() {
        val endData = data.copy(
            chapterPage = 10,
            chapterTotalPages = 10,
            bookPage = 1027,
            bookTotalPages = 1027,
        )
        assertEquals("Last page", ReaderStatusBarFormatter.formatItem(ReaderStatusBarItem.CHAPTER_PAGES_LEFT, endData))
        assertEquals("End of book", ReaderStatusBarFormatter.formatItem(ReaderStatusBarItem.BOOK_PAGES_LEFT, endData))
        assertEquals("100%", ReaderStatusBarFormatter.formatItem(ReaderStatusBarItem.CHAPTER_PERCENT, endData))
        assertEquals("100%", ReaderStatusBarFormatter.formatItem(ReaderStatusBarItem.BOOK_PERCENT, endData))
    }

    @Test
    fun `joins multiple ordered items in a slot and summarizes config`() {
        val slotText = ReaderStatusBarFormatter.formatSlot(
            listOf(
                ReaderStatusBarItem.CHAPTER_PAGES_LEFT,
                ReaderStatusBarItem.CHAPTER_PERCENT,
            ),
            data,
        )
        assertEquals("7 left in ch.  ·  30%", slotText)

        val config = ReaderStatusBarConfig()
        assertTrue(config.itemsFor(ReaderStatusBarSlot.LEFT).contains(ReaderStatusBarItem.CHAPTER_PAGES_LEFT))
        val hiddenSummary = ReaderStatusBarFormatter.summarizeConfig(config.copy(enabled = false))
        assertEquals("Hidden while reading", hiddenSummary)
    }

    @Test
    fun `resolves most recently read chapter and exact page offset on auto-resume`() {
        val chapters = listOf(
            Chapter(
                id = "c1",
                workId = "w1",
                sourceId = "s1",
                number = 1f,
                title = "Cover",
                pageCount = 2,
                currentPage = 2,
                isRead = true,
                lastReadAt = 1_000L,
                updatedAt = 1_000L,
            ),
            Chapter(
                id = "c2",
                workId = "w1",
                sourceId = "s1",
                number = 2f,
                title = "Chapter 1",
                pageCount = 14,
                currentPage = 10,
                isRead = false,
                lastReadAt = 5_000L,
                updatedAt = 5_000L,
            ),
            Chapter(
                id = "c3",
                workId = "w1",
                sourceId = "s1",
                number = 3f,
                title = "Chapter 2",
                pageCount = 12,
                currentPage = 0,
                isRead = false,
                lastReadAt = null,
                updatedAt = 1_000L,
            ),
        )

        val (chapterIdx, pageOffset) = resolveInitialBookResume(
            requestedChapterIndex = -1,
            dbChapters = chapters,
            work = null,
            totalUnits = 3,
            isPdf = false,
        )
        assertEquals(1, chapterIdx)
        assertEquals(9, pageOffset)

        val (explicitIdx, explicitOffset) = resolveInitialBookResume(
            requestedChapterIndex = 0,
            dbChapters = chapters,
            work = null,
            totalUnits = 3,
            isPdf = false,
        )
        assertEquals(0, explicitIdx)
        assertEquals(0, explicitOffset)
    }
}
