package app.capsa.feature.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenLibrarySummaryTest {
    @Test
    fun readsBothShapesAndStripsMarkup() {
        assertEquals("Plain.", parseOpenLibrarySummary("""{"description":{"type":"/type/text","value":"Plain."}}"""))
        assertEquals(
            "Bold intro\n\nSee this book.",
            parseOpenLibrarySummary(
                """{"description":"**Bold intro**\r\n\r\nSee [this book](https://x.y). ([source][1])""" +
                    """\r\n\r\n----------\r\nAlso contained in: other\r\n[1]: https://x.y"}""",
            ),
        )
        assertNull(parseOpenLibrarySummary("""{"title":"No description"}"""))
    }
}
