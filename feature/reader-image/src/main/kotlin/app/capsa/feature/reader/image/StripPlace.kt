package app.capsa.feature.reader.image

import app.capsa.core.model.Chapter
import app.capsa.core.model.FilePosition
import app.capsa.core.model.savedFilePosition

/** What the top of the screen shows in a webtoon: [fraction] of the tile at [index] has scrolled past. */
data class StripPlace(val index: Int = 0, val fraction: Float = 0f)

/** The same place without tiles, which are only how this app cuts tall images. */
internal fun StripPlace.toFilePosition(tiles: List<ComicStripTile>): FilePosition? {
    val tile = tiles.getOrNull(index) ?: return null
    return FilePosition(tile.pageIndex, (tile.cropTop + fraction.toDouble() * tile.tileHeight) / tile.sourceHeight)
}

/** Where [chapter] was left. Places saved by older versions, or outside of [tiles], only have a tile number. */
internal fun savedStripPlace(chapter: Chapter?, tiles: List<ComicStripTile>): StripPlace {
    chapter?.savedFilePosition()?.let { findStripPlace(it, tiles) }?.let { return it }
    val savedTile = (chapter?.currentPage ?: 0) - 1
    return StripPlace(savedTile.coerceIn(0, tiles.lastIndex.coerceAtLeast(0)))
}

private fun findStripPlace(position: FilePosition, tiles: List<ComicStripTile>): StripPlace? {
    val imageHeight = tiles.firstOrNull { it.pageIndex == position.page }?.sourceHeight ?: return null
    val y = position.inPage * imageHeight
    val index = tiles.indexOfLast { it.pageIndex == position.page && it.cropTop <= y }
    val tile = tiles.getOrNull(index) ?: return null
    return StripPlace(index, ((y - tile.cropTop) / tile.tileHeight).toFloat().coerceIn(0f, 1f))
}
