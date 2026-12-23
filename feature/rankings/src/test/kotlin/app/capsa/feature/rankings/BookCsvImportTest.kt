package app.capsa.feature.rankings

import app.capsa.core.model.ReadingStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class BookCsvImportTest {

    @Test
    fun `maps StoryGraph and Goodreads statuses`() {
        val expected = mapOf(
            "read" to ReadingStatus.COMPLETED,
            "to-read" to ReadingStatus.PLAN_TO_READ,
            "to read" to ReadingStatus.PLAN_TO_READ,
            "currently-reading" to ReadingStatus.READING,
            "did-not-finish" to ReadingStatus.DROPPED,
            "dnf" to ReadingStatus.DROPPED,
            "paused" to ReadingStatus.ON_HOLD,
            "" to ReadingStatus.PLAN_TO_READ,
        )
        val rows = expected.keys.joinToString("\n") { "Book,Some Author,$it,4.5" }

        val works = parseBookCsvToWorks("Title,Authors,Read Status,Star Rating\n$rows", "StoryGraph")

        assertEquals(expected.values.toList(), works.map { it.status })
        assertEquals(listOf(ReadingStatus.COMPLETED), works.filter { it.progressPercent == 1f }.map { it.status })
    }
}
