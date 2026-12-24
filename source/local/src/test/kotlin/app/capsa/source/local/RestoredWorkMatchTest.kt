package app.capsa.source.local

import app.capsa.core.model.Chapter
import app.capsa.core.model.MediaType
import app.capsa.core.model.Work
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestoredWorkMatchTest {
    private val book = Work(mediaType = MediaType.BOOK, title = "Emma", authors = listOf("Jane Austen"))

    private fun chapters(count: Int, volume: Float? = null, title: String = "Chapter") = List(count) {
        Chapter(workId = "w", sourceId = "s", number = it + 1f, volume = volume, title = "$title $it")
    }

    @Test
    fun `matches the same book even after the reader renamed its chapters`() {
        val restored = book.copy(id = "restored", progressPercent = 0.4f)
        assertTrue(isSameBook(book, chapters(3), restored, chapters(3, title = "Renamed").reversed()))
    }

    @Test
    fun `keeps other books apart`() {
        assertFalse("bookmark only", isSameBook(book, chapters(3), book, emptyList()))
        assertFalse("no chapters at all", isSameBook(book, emptyList(), book, emptyList()))
        assertFalse("other edition", isSameBook(book, chapters(3), book, chapters(4)))
        assertFalse("other volume", isSameBook(book, chapters(1, volume = 1f), book, chapters(1, volume = 2f)))
        assertFalse("other author", isSameBook(book, chapters(3), book.copy(authors = emptyList()), chapters(3)))
        assertFalse("other title", isSameBook(book, chapters(3), book.copy(title = "Emma II"), chapters(3)))
    }
}
