package app.capsa.source.local

/** A volume or a chapter inside a comic file. It ends where the next one starts. */
internal data class ComicFilePart(
    val firstPage: Int,
    val volume: Float?,
    val number: Float?,
    val title: String? = null,
)

/**
 * Finds the volumes or chapters inside one comic file, from the bookmarks of its `ComicInfo.xml`, else its folders, else
 * the names of its images, given in page order. A cut is only made if every page has its place and the numbers go up;
 * otherwise the list is empty and the file stays in one piece.
 */
internal fun detectComicParts(imageNames: List<String>, bookmarks: Map<Int, String>): List<ComicFilePart> =
    partsFromBookmarks(imageNames.size, bookmarks)
        ?: partsFromFolders(imageNames)
        ?: partsFromImageNames(imageNames)
        ?: emptyList()

private fun partsFromBookmarks(pageCount: Int, bookmarks: Map<Int, String>): List<ComicFilePart>? {
    val marks = bookmarks.filter { (page, title) -> page in 0 until pageCount && title.isNotBlank() }.toSortedMap()
    if (marks.size < 2) return null
    val numbered = marks.map { (page, title) ->
        val (volume, chapter) = ComicNames.markersIn(title)
        ComicFilePart(page, volume, chapter, title.trim())
    }
    // Names such as "Cover" or "Extras" have no number, so the order of the bookmarks gives it.
    val parts = numbered.takeIf { all -> all.all { it.isNumbered } && goesUp(all) }
        ?: numbered.mapIndexed { i, part -> part.copy(volume = null, number = i + 1f) }
    // The pages before the first bookmark, usually the cover, go with it.
    return listOf(parts.first().copy(firstPage = 0)) + parts.drop(1)
}

private fun partsFromFolders(imageNames: List<String>): List<ComicFilePart>? {
    val folders = imageNames.map { name -> name.split('/').dropLast(1).filter { it.isNotEmpty() } }
    val shortest = folders.minOfOrNull { it.size } ?: return null
    val sharedDepth = (0 until shortest).takeWhile { depth -> folders.all { it[depth] == folders[0][depth] } }.size
    return cutWhereNumberChanges(
        folders.map { path ->
            // An image next to the folders belongs to none of them.
            val folder = path.getOrNull(sharedDepth) ?: return null
            val (volume, chapter) = ComicNames.markersIn(folder)
            if (volume == null && chapter == null) null to ComicNames.onlyNumberIn(folder) else volume to chapter
        },
    )
}

private fun partsFromImageNames(imageNames: List<String>): List<ComicFilePart>? {
    val markers = imageNames.map { ComicNames.markersIn(it.substringAfterLast('/').substringBeforeLast('.')) }
    val volumes = markers.map { it.first }
    val byVolume = volumes.distinct().size > 1 && null !in volumes
    val parts = cutWhereNumberChanges(
        markers.map { (volume, chapter) ->
            if (byVolume) volume to null else volume.takeIf { volumes.distinct().size == 1 } to chapter
        },
        needsChapter = !byVolume,
    )
    // "c01.jpg", "c02.jpg" are pages, not chapters.
    return parts?.takeIf { imageNames.size >= it.size * MIN_PAGES_PER_NAMED_PART }
}

private fun cutWhereNumberChanges(
    pages: List<Pair<Float?, Float?>>,
    needsChapter: Boolean = false,
): List<ComicFilePart>? {
    if (pages.any { (volume, chapter) -> chapter == null && (needsChapter || volume == null) }) return null
    val parts = pages.withIndex()
        .filter { (i, page) -> i == 0 || page != pages[i - 1] }
        .map { (i, page) -> ComicFilePart(i, page.first, page.second) }
    return parts.takeIf { it.size > 1 && goesUp(it) }
}

private val ComicFilePart.isNumbered: Boolean get() = volume != null || number != null

/** Compared the way the library sorts them, so the parts are listed in page order. */
private fun goesUp(parts: List<ComicFilePart>): Boolean = parts.zipWithNext().all { (a, b) ->
    compareValuesBy(a, b, { it.volume ?: 0f }, { it.number ?: 0f }) < 0
}

private const val MIN_PAGES_PER_NAMED_PART = 4
