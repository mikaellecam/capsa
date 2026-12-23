package app.capsa.feature.library

import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.Work
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryUiStateTest {
    @Test
    fun plannedBookIsInTheLibraryOnlyWhenItHasAFile() {
        val works = listOf(
            Work(id = "reading", mediaType = MediaType.BOOK, title = "A", status = ReadingStatus.READING),
            Work(id = "downloaded", mediaType = MediaType.BOOK, title = "B", status = ReadingStatus.PLAN_TO_READ),
            Work(id = "wished", mediaType = MediaType.BOOK, title = "C", status = ReadingStatus.PLAN_TO_READ),
        )

        val state = buildLibraryUiState(
            allWorks = works,
            workIdsWithFile = setOf("reading", "downloaded"),
            shelves = emptyList(),
            entries = emptyList(),
            control = LibraryControlState(),
        )

        assertEquals(listOf("reading", "downloaded"), state.allLibraryWorks.map { it.id })
        assertEquals(2, state.wishlistCount)
    }
}
