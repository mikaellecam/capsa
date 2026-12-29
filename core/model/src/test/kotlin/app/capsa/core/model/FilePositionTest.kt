package app.capsa.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FilePositionTest {
    private fun saved(locator: String?) =
        Chapter(workId = "w", sourceId = "s", title = "", progressLocator = locator).savedFilePosition()

    @Test
    fun `positions are written as every device expects them`() {
        assertEquals("""{"v":2,"page":14,"pages":190}""", buildPageLocator(13, 190))
        assertEquals(
            """{"v":2,"image":14,"inImage":0.35,"images":60}""",
            buildStripLocator(FilePosition(13, 0.35), 60),
        )
    }

    @Test
    fun `positions are read back`() {
        assertEquals(FilePosition(13), saved(buildPageLocator(13, 190)))
        assertEquals(FilePosition(13, 0.123457), saved(buildStripLocator(FilePosition(13, 0.12345678), 60)))
    }

    @Test
    fun `older and damaged positions are left to the page number`() {
        listOf(
            null,
            "",
            "page:3/20",
            "strip:3/20",
            "[]",
            """{"chapter":3,"progression":0.1}""",
            """{"v":2,"page":0}""",
            """{"v":2,"page":{}}""",
            """{"v":[],"page":3}""",
            """{"v":3,"page":3}""",
        ).forEach { assertNull(it, saved(it)) }
        assertEquals(FilePosition(2), saved("""{"v":2,"image":3,"inImage":7}"""))
    }
}
