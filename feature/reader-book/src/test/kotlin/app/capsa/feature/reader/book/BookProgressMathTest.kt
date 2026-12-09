package app.capsa.feature.reader.book

import org.junit.Assert.assertEquals
import org.junit.Test

class BookProgressMathTest {

    @Test
    fun `computes book-wide page index and resolves scrub targets across chapters`() {
        val counts = mapOf(0 to 10, 1 to 20, 2 to 15)
        val total = computeBookTotalPages(
            totalUnits = 3,
            currentIndex = 1,
            currentChapterPages = 20,
            chapterPageCounts = counts,
        )
        assertEquals(45, total)

        val current = computeBookCurrentPageIndex(
            currentIndex = 1,
            currentVirtualPage = 5,
            currentChapterPages = 20,
            chapterPageCounts = counts,
        )
        assertEquals(15, current)

        val locInCh2 = resolveBookPageLocation(
            targetBookPage = 35,
            totalUnits = 3,
            currentIndex = 1,
            currentChapterPages = 20,
            chapterPageCounts = counts,
        )
        assertEquals(2, locInCh2.chapterIndex)
        assertEquals(5, locInCh2.pageInChapter)
        assertEquals(15, locInCh2.chapterPageCount)
        assertEquals(5f / 14f, locInCh2.chapterFraction, 0.001f)
    }
}
