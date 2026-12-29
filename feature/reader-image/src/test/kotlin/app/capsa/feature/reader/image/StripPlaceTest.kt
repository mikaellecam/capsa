package app.capsa.feature.reader.image

import app.capsa.core.model.Chapter
import app.capsa.core.model.FilePosition
import app.capsa.core.model.buildPageLocator
import app.capsa.core.model.buildStripLocator
import org.junit.Assert.assertEquals
import org.junit.Test

class StripPlaceTest {
    private fun image(page: Int, height: Int) =
        ImageTilingDecoder.buildVerticalTiles(page, "$page.jpg", ComicImageFormat.JPEG, width = 800, height = height)

    /** The second volume of a file: images 10 to 12, the middle one cut into several tiles. */
    private val tiles = image(10, 1_000) + image(11, 10_000) + image(12, 1_000)

    private fun chapter(locator: String?, currentPage: Int = 0) =
        Chapter(workId = "w", sourceId = "s", title = "", currentPage = currentPage, progressLocator = locator)

    @Test
    fun `a place is saved by image, whatever the tiles are`() {
        assertEquals(FilePosition(10, 0.5), StripPlace(0, 0.5f).toFilePosition(tiles))
        val secondTile = tiles[2]
        assertEquals(1, secondTile.tileIndex)
        assertEquals(FilePosition(11, secondTile.cropTop / 10_000.0), StripPlace(2).toFilePosition(tiles))
        assertEquals(null, StripPlace(99).toFilePosition(tiles))
    }

    @Test
    fun `every place is found again to the pixel`() {
        tiles.forEachIndexed { index, tile ->
            listOf(0, 1, tile.tileHeight / 3, tile.tileHeight - 1).forEach { y ->
                val place = StripPlace(index, y.toFloat() / tile.tileHeight)
                val locator = buildStripLocator(place.toFilePosition(tiles)!!, imageCount = 13)
                val found = savedStripPlace(chapter(locator), tiles)
                val foundTile = tiles[found.index]
                assertEquals(tile.pageIndex, foundTile.pageIndex)
                val foundY = foundTile.cropTop + found.fraction * foundTile.tileHeight
                assertEquals((tile.cropTop + y).toFloat(), foundY, 0.1f)
            }
        }
    }

    @Test
    fun `the end of an image stays at its end`() {
        val end = buildStripLocator(FilePosition(12, 1.0), imageCount = 13)
        assertEquals(StripPlace(tiles.lastIndex, 1f), savedStripPlace(chapter(end), tiles))
    }

    @Test
    fun `other places fall back to the tile number`() {
        assertEquals("older format", StripPlace(3), savedStripPlace(chapter("strip:4/9", currentPage = 4), tiles))
        val otherVolume = buildPageLocator(2, 13)
        assertEquals("another volume", StripPlace(1), savedStripPlace(chapter(otherVolume, currentPage = 2), tiles))
        assertEquals("saved as a manga", StripPlace(1), savedStripPlace(chapter(buildPageLocator(11, 13)), tiles))
        assertEquals("never opened", StripPlace(0), savedStripPlace(chapter(null), tiles))
        assertEquals("too far", StripPlace(tiles.lastIndex), savedStripPlace(chapter(null, currentPage = 99), tiles))
    }
}
