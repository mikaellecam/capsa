package app.capsa.feature.reader.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageTilingDecoderTest {

    @Test
    fun normalHeightImageProducesSingleTile() {
        val tiles = ImageTilingDecoder.buildVerticalTiles(
            pageIndex = 0,
            entryName = "001.jpg",
            format = ComicImageFormat.JPEG,
            width = 1080,
            height = 1920,
        )
        assertEquals(1, tiles.size)
        assertEquals(0, tiles[0].cropTop)
        assertEquals(1920, tiles[0].cropBottom)
        assertEquals(1920, tiles[0].tileHeight)
    }

    @Test
    fun stripJustOver8192PxBalancesTilesWithoutTinySliver() {
        val tiles = ImageTilingDecoder.buildVerticalTiles(
            pageIndex = 2,
            entryName = "episode_01.jpg",
            format = ComicImageFormat.JPEG,
            width = 1080,
            height = 8200,
        )
        assertEquals(4, tiles.size)
        assertEquals(0, tiles.first().cropTop)
        assertEquals(8200, tiles.last().cropBottom)
        tiles.forEach { tile ->
            assertEquals(2050, tile.tileHeight)
            assertTrue(tile.tileHeight <= ComicArchivePageSource.MAX_GPU_TEXTURE_PX)
        }
    }

    @Test
    fun ultraTallWebtoonStripSplitsContiguouslyWithinGpuTextureLimit() {
        val totalHeight = 32_500
        val tiles = ImageTilingDecoder.buildVerticalTiles(
            pageIndex = 0,
            entryName = "long_strip.png",
            format = ComicImageFormat.PNG,
            width = 1200,
            height = totalHeight,
        )
        assertTrue("Expected at least 14 tiles, got ${tiles.size}", tiles.size >= 14)
        var expectedTop = 0
        tiles.forEachIndexed { index, tile ->
            assertEquals(index, tile.tileIndex)
            assertEquals(expectedTop, tile.cropTop)
            assertTrue(tile.tileHeight <= ComicArchivePageSource.MAX_BALANCED_TILE_HEIGHT_PX)
            assertTrue(tile.tileHeight >= 1500)
            expectedTop = tile.cropBottom
        }
        assertEquals(totalHeight, expectedTop)
    }

    @Test
    fun stripPixelBudgetAllowsUltraTallRegionDecodableFormatsOnly() {
        assertTrue(
            ImageTilingDecoder.isWithinStripPixelBudget(
                width = 1440,
                height = 60_000,
                format = ComicImageFormat.JPEG,
            ),
        )
        assertTrue(
            ImageTilingDecoder.isWithinStripPixelBudget(
                width = 1440,
                height = 60_000,
                format = ComicImageFormat.WEBP,
            ),
        )
        assertFalse(
            ImageTilingDecoder.isWithinStripPixelBudget(
                width = 1440,
                height = 60_000,
                format = ComicImageFormat.GIF,
            ),
        )
        assertFalse(
            ImageTilingDecoder.isWithinStripPixelBudget(
                width = 10_000,
                height = 20_000,
                format = ComicImageFormat.JPEG,
            ),
        )
    }

    @Test
    fun tileSubsamplePreservesViewportSharpnessWhileEnforcingGpuCeiling() {
        // 1600px strip on 1080px screen must stay at sample 1 (1600/2 = 800 < 1080 would blur)
        assertEquals(
            1,
            ImageTilingDecoder.computeTileInSampleSize(
                srcWidth = 1600,
                srcHeight = 2050,
                targetWidth = 1080,
                maxTexturePx = 4096,
            ),
        )
        // 2800px strip on 1080px screen safely halves to 1400px (>= 1080px) for 4x RAM savings
        assertEquals(
            2,
            ImageTilingDecoder.computeTileInSampleSize(
                srcWidth = 2800,
                srcHeight = 2050,
                targetWidth = 1080,
                maxTexturePx = 4096,
            ),
        )
        // 6000px strip on 1080px screen subsamples by 4 -> 1500px (>= 1080px) and <= 4096px
        assertEquals(
            4,
            ImageTilingDecoder.computeTileInSampleSize(
                srcWidth = 6000,
                srcHeight = 2050,
                targetWidth = 1080,
                maxTexturePx = 4096,
            ),
        )
        // Any dimension exceeding maxTexturePx must force power-of-2 reduction even if targetWidth is large
        assertEquals(
            2,
            ImageTilingDecoder.computeTileInSampleSize(
                srcWidth = 5000,
                srcHeight = 2050,
                targetWidth = 3000,
                maxTexturePx = 4096,
            ),
        )
    }

    @Test
    fun pageSubsampleNeverDropsBelowTheRequestedSize() {
        // 2450px halved would be 1225px, which the screen then stretches into a blurry page
        assertEquals(1, ImageTilingDecoder.computePageInSampleSize(longestSide = 2450, maxDimensionPx = 2400))
        assertEquals(1, ImageTilingDecoder.computePageInSampleSize(longestSide = 4799, maxDimensionPx = 2400))
        assertEquals(2, ImageTilingDecoder.computePageInSampleSize(longestSide = 4800, maxDimensionPx = 2400))
        assertEquals(4, ImageTilingDecoder.computePageInSampleSize(longestSide = 10_000, maxDimensionPx = 2400))
    }
}
