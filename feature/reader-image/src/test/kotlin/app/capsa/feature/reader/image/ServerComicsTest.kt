package app.capsa.feature.reader.image

import app.capsa.source.server.ServerPage
import org.junit.Assert.assertEquals
import org.junit.Test

class ServerComicsTest {

    @Test
    fun `an image that can't be read keeps its place`() {
        val layout = layOutServerPages(
            listOf(ServerPage(800, 1200), ServerPage(), ServerPage(800, Int.MAX_VALUE), ServerPage(800, 9000)),
        )
        assertEquals(listOf("1", "2", "3", "4"), layout.pages.map { it.entryName })
        assertEquals(setOf("2", "3"), layout.unreadable)
        assertEquals("only the tall one is cut", listOf(1, 1, 1, 4), layout.pages.map { it.tileCount })
        assertEquals(listOf(0, 1, 2, 3, 3, 3, 3), layout.tiles.map { it.pageIndex })
        assertEquals(9000, layout.tiles.last().cropBottom)
    }
}
