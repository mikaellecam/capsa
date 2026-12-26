package app.capsa.feature.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebChapterTest {
    private fun found(vararg images: String) =
        """{"url":"https://example.org/1","title":" One ","images":[${images.joinToString { "\"$it\"" }}]}"""

    @Test
    fun keepsOnlyPublicHttpsImages() {
        val chapter = parseFoundPages(
            found(
                "https://example.org/1.jpg",
                "http://example.org/2.jpg",
                "https://192.168.1.1/3.jpg",
                "file:///sdcard/4.jpg",
                "https://example.org/5.jpg",
                "https://example.org/6.jpg",
            ),
        )
        assertEquals(listOf("1", "5", "6"), chapter?.images?.map { it.substringAfterLast('/').removeSuffix(".jpg") })
        assertEquals("One", chapter?.title)
    }

    @Test
    fun ignoresPagesWithoutAChapter() {
        assertNull(parseFoundPages(found("https://example.org/1.jpg", "https://example.org/2.jpg")))
        assertNull(parseFoundPages("null"))
        assertNull(parseFoundPages(null))
    }
}
