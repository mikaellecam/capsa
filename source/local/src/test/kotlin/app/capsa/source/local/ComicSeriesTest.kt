package app.capsa.source.local

import app.capsa.core.model.Chapter
import app.capsa.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicSeriesTest {
    private fun series(vararg paths: String): List<String?> =
        findSeriesOfFiles(paths.map { it.split('/') })
            .map { it?.run { listOf(seriesTitle, volume, chapter).joinToString("|") } }

    private fun parts(names: List<String>, bookmarks: Map<Int, String> = emptyMap()): List<String> =
        detectComicParts(names, bookmarks).map { "${it.firstPage}:${it.volume}/${it.number}" }

    private fun pages(prefix: String, count: Int) = List(count) { prefix + "%03d.jpg".format(it + 1) }

    @Test
    fun `reads the series from a file name`() {
        assertEquals(ParsedComicName("Berserk", 1f, null), ComicNames.parseFile("Berserk v01 (2003) (Digital).cbz"))
        assertEquals(ParsedComicName("Berserk", 2f, null), ComicNames.parseFile("Berserk_Tome 02 - Le bras.cbz"))
        assertEquals(ParsedComicName("One Piece", null, 1044.5f), ComicNames.parseFile("One Piece #1044.5.cbz"))
        assertEquals(ParsedComicName("Fahrenheit 451", null, null), ComicNames.parseFile("Fahrenheit 451.cbz"))
        assertEquals(ParsedComicName("v01", 1f, null, isTitled = false), ComicNames.parseFile("v01.cbz"))
        assertEquals("one piece", ComicNames.seriesKey("One-Piece!"))
    }

    @Test
    fun `a folder of files is one series`() {
        assertEquals(
            listOf("Berserk|1.0|null", "Berserk|2.0|null"),
            series("Manga/Berserk/v01.cbz", "Manga/Berserk/v02.cbz"),
        )
        assertEquals(
            listOf("Berserk|1.0|1.0", "Berserk|2.0|9.0"),
            series("Berserk/Volume 01/ch001.cbz", "Berserk/Volume 02/Chapter 9 - Dawn.cbz"),
        )
        assertEquals(
            listOf("Dragon Ball|null|1.0", "Dragon Ball|null|2.0"),
            series("Dragon Ball/001 - Bulma.cbz", "Dragon Ball/002.cbz"),
        )
        assertEquals(listOf("Naruto|3.0|21.0"), series("Naruto/Vol. 3/Naruto ch021.cbz"))
    }

    @Test
    fun `different series in one folder stay apart`() {
        assertEquals(
            listOf("Berserk|1.0|null", "Vagabond|1.0|null", null, null),
            series("Manga/Berserk v01.cbz", "Manga/Vagabond v01.cbz", "Manga/Akira.cbz", "Manga/Fahrenheit 451.cbz"),
        )
        assertEquals(
            listOf("Berserk|null|1.0", "Berserk|null|2.0", null),
            series("Manga/Berserk 01.cbz", "Manga/Berserk 02.cbz", "Manga/Blade Runner 2049.cbz"),
        )
        assertEquals(listOf<String?>(null), series("Manga/20th Century Boys.cbz"))
    }

    @Test
    fun `finds the volumes inside one file`() {
        val folders = pages("Berserk/Vol 01/", 5) + pages("Berserk/Vol 02/", 6) + pages("Berserk/Vol 10/", 2)
        assertEquals(listOf("0:1.0/null", "5:2.0/null", "11:10.0/null"), parts(folders))
        assertEquals(listOf("0:null/1.0", "3:null/2.0"), parts(pages("01/", 3) + pages("02/", 3)))
        val named = pages("Naruto v01 p", 4) + pages("Naruto v02 p", 5)
        assertEquals(listOf("0:1.0/null", "4:2.0/null"), parts(named))
        val chapters = pages("Naruto - c008 (v02) - p", 4) + pages("Naruto - c009 (v02) - p", 5)
        assertEquals(listOf("0:2.0/8.0", "4:2.0/9.0"), parts(chapters))
    }

    @Test
    fun `leaves a file in one piece when in doubt`() {
        val folders = pages("v1/", 4) + pages("v2/", 4)
        assertTrue("a page outside the folders", parts(listOf("cover.jpg") + folders).isEmpty())
        assertTrue("a folder without number", parts(pages("Extras/", 4) + pages("Vol 1/", 4)).isEmpty())
        assertTrue("numbers going down", parts(pages("a v2/", 4) + pages("b v1/", 4)).isEmpty())
        assertTrue("one folder", parts(pages("Berserk v01/", 8)).isEmpty())
        assertTrue("numbered pages", parts(List(20) { "c%02d.jpg".format(it + 1) }).isEmpty())
        assertTrue("plain pages", parts(pages("", 20)).isEmpty())
    }

    @Test
    fun `bookmarks come first`() {
        val folders = pages("v1/", 5) + pages("v2/", 5)
        assertEquals(listOf("0:null/1.0", "4:null/2.0"), parts(folders, mapOf(1 to "Chapter 1", 4 to "Chapter 2")))
        val oneWithoutNumber = mapOf(0 to "Cover", 4 to "Chapter 7")
        assertEquals("numbered in order", listOf("0:null/1.0", "4:null/2.0"), parts(folders, oneWithoutNumber))
        assertEquals("outside the file", 2, parts(folders, mapOf(0 to "Chapter 1", 40 to "Chapter 2")).size)
    }

    @Test
    fun `a file linked by hand`() {
        fun file(isNumbered: Boolean, volume: Float?) = ComicFileReader(
            ExtractedMetadata(MediaType.MANGA, "x", volumeNumber = volume, isNumbered = isNumbered),
        )
        fun chapter(volume: Float, source: String) =
            Chapter(id = "$volume", workId = "w", sourceId = source, volume = volume, number = 1f, title = "")
        val one = listOf(chapter(1f, "a"))
        val two = one + chapter(2f, "b")
        fun ComicFileReader.link(existing: List<Chapter>, vararg live: String) =
            partsFor("w", "new", "Extras.cbz", existing, live.toSet())
                .map { Triple(it.id in setOf("1.0", "2.0"), it.volume, it.number) }

        assertEquals("next volume", listOf(Triple(false, 2f, 1f)), file(true, 2f).link(one, "a"))
        assertEquals("another copy", emptyList<Any>(), file(false, null).link(one, "a"))
        assertEquals("after the last", listOf(Triple(false, 2f, 2f)), file(false, null).link(two, "a", "b"))
        assertEquals("lost file", listOf(Triple(true, 2f, 1f)), file(false, null).link(two, "a"))
    }
}
