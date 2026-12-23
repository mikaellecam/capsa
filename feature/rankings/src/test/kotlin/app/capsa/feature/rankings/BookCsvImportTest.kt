package app.capsa.feature.rankings

import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.Work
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

    @Test
    fun `keeps multi-line reviews in one record`() {
        val csv = "\uFEFFTitle,Authors,Read Status,Star Rating,Review\r\n" +
            "\"One, Two\",Ann Lee,read,4,\"Great.\r\n\r\nThe \"\"end\"\", really,\nloved it\"\r\n" +
            "The 5\" Disk,Bo Ray,to-read,,\r\n" +
            "Three,Cy Fox,read,3,\r\n"

        val works = parseBookCsvToWorks(csv, "StoryGraph")

        assertEquals(listOf("One, Two", "The 5\" Disk", "Three"), works.map { it.title })
        assertEquals(listOf(8f, null, 6f), works.map { it.personalRating })
    }

    @Test
    fun `skips works already in the library or repeated in the file`() {
        fun work(title: String, author: String? = null, type: MediaType = MediaType.BOOK) =
            Work(mediaType = type, title = title, authors = listOfNotNull(author))

        val existing = listOf(work("Dune", "Frank Herbert"), work("Emma"), work("Berserk", type = MediaType.MANGA))
        val imported = listOf(
            work(" dune", "Frank  Herbert"),
            work("Dune", "Someone Else"),
            work("Emma", "Jane Austen"),
            work("Berserk"),
            work("Berserk", type = MediaType.WEBTOON),
            work("New", "Ann Lee"),
            work("New", "Ann Lee"),
        )

        val added = selectNewWorks(imported, existing)

        assertEquals(listOf(imported[1], imported[3], imported[5]), added)
        assertEquals(emptyList<Work>(), selectNewWorks(added, existing + added))
    }
}
