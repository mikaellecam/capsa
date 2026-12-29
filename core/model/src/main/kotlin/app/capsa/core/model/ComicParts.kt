package app.capsa.core.model

import kotlin.math.floor

/*
 * A comic's Chapter is a part of a file: it starts at `firstPage` and ends where the file's next part starts. One file
 * can hold many parts, and one title can have many files. `currentPage` counts from the start of the part.
 */

/** "Vol. 3 · Ch. 12". */
fun partLabel(volume: Float?, number: Float?): String = listOfNotNull(
    volume?.let { "Vol. ${formatPartNumber(it)}" },
    number?.let { "Ch. ${formatPartNumber(it)}" },
).joinToString(" · ")

private fun formatPartNumber(value: Float): String = value.toString().removeSuffix(".0")

/** The pages of [part] within its file of [filePageCount] pages. */
fun pagesOfPart(part: Chapter, parts: List<Chapter>, filePageCount: Int): IntRange {
    val start = part.firstPage.coerceIn(0, filePageCount)
    val next = parts.filter { it.sourceId == part.sourceId && it.firstPage > part.firstPage }
        .minOfOrNull { it.firstPage }
    return start until (next ?: filePageCount).coerceIn(start, filePageCount)
}

/**
 * How much of a title is read at [fraction] of the part at [index]. Long volumes count for more than short ones, so
 * cutting a file or joining parts does not move the percentage.
 */
fun overallProgress(parts: List<Chapter>, index: Int, fraction: Float): Float {
    if (parts.isEmpty()) return fraction
    // A page count of 0 or 1 means that it is not known.
    val weights = parts.map { it.pageCount }.takeIf { all -> all.all { it > 1 } } ?: List(parts.size) { 1 }
    return (weights.take(index).sum() + weights.getOrElse(index) { 0 } * fraction) / weights.sum()
}

/** The part just before [part] in the same file, which [part] can be joined to. */
fun previousPartInFile(part: Chapter, parts: List<Chapter>): Chapter? =
    parts.filter { it.sourceId == part.sourceId && it.firstPage < part.firstPage }.maxByOrNull { it.firstPage }

/**
 * Starts a new part at [filePage], inside [part]. Returns the rows to save: [part], shortened, the new part, and the
 * volumes after it when their number had to move up. [partPageCount] is how many pages [part] has, and
 * [positionsBefore] how many pages (or strips) of it come before the cut.
 */
fun cutPart(
    part: Chapter,
    parts: List<Chapter>,
    filePage: Int,
    partPageCount: Int,
    positionsBefore: Int,
): List<Chapter> {
    val pagesBefore = filePage - part.firstPage
    if (pagesBefore !in 1 until partPageCount) return emptyList()

    val isByChapter = isCutIntoChapters(part, parts)
    val first = part.copy(
        volume = if (isByChapter) part.volume else part.volume ?: 1f,
        pageCount = pagesBefore,
        // Past the cut, the reader is no longer in this part. Whether they read it or jumped over it is not known.
        currentPage = part.currentPage.takeIf { it <= positionsBefore } ?: 0,
        progressLocator = null,
    )
    val second = first.copy(
        id = UuidV7.generate(),
        title = "",
        firstPage = filePage,
        pageCount = partPageCount - pagesBefore,
        currentPage = 0,
        lastReadAt = null,
    )
    val after = parts.filter { it.sourceId == part.sourceId && it.firstPage > part.firstPage }.sortedBy { it.firstPage }
    if (isByChapter) {
        val number = part.number ?: 1f
        val next = after.firstOrNull()?.number
        // Chapter numbers are the author's, so the ones that follow never change: the new one goes in between.
        val between = (floor(number) + 1f).takeIf { next == null || it < next } ?: ((number + next!!) / 2f)
        return listOf(first.copy(number = number), second.copy(number = between)).map { it.withLabel(it.number) }
    }

    // The first cut of a file turns its only part into volume 1, whatever it was called.
    val isFirstCut = part.volume == null
    val changed = mutableListOf(if (isFirstCut) first.copy(title = "").withLabel(null) else first.withLabel(null))
    var volume = first.volume ?: 1f
    for (following in listOf(second) + after) {
        if (following !== second && (following.volume ?: 1f) > volume) break
        volume = floor(volume) + 1f
        changed += following.copy(volume = volume).withLabel(null)
    }
    return changed
}

/** A file is cut into volumes, unless its parts are chapters already or the next volume is another file. */
private fun isCutIntoChapters(part: Chapter, parts: List<Chapter>): Boolean {
    val (sameFile, otherFiles) = parts.partition { it.sourceId == part.sourceId }
    val hasChapters = sameFile.size > 1 && sameFile.mapNotNull { it.volume }.distinct().size <= 1
    val nextVolume = part.volume?.let { floor(it) + 1f }
    return hasChapters || (nextVolume != null && otherFiles.any { it.volume == nextVolume })
}

/** Renames a part after its numbers, unless it has a title of its own. */
private fun Chapter.withLabel(number: Float?): Chapter =
    if (title.matches(GENERATED_LABEL)) copy(title = partLabel(volume, number)) else this

private val GENERATED_LABEL = Regex("""(Vol\. [\d.]+)?( · )?(Ch\. [\d.]+)?( · \d+ pp)?""")

/**
 * The reverse of [cutPart]: [previous] gets the pages of [part], which the caller removes. Returns the rows to save,
 * [previous] first, then the volumes after it that move back down.
 */
fun joinToPrevious(previous: Chapter, part: Chapter, parts: List<Chapter>, positionsInPrevious: Int): List<Chapter> {
    val joined = previous.copy(
        pageCount = previous.pageCount + part.pageCount,
        currentPage = positionsInPrevious + part.currentPage,
        isRead = previous.isRead && part.isRead,
        progressLocator = null,
        lastReadAt = listOfNotNull(previous.lastReadAt, part.lastReadAt).maxOrNull(),
    )
    var volume = part.volume?.takeIf { it != previous.volume } ?: return listOf(joined)
    val movedDown = parts.filter { it.sourceId == part.sourceId && it.firstPage > part.firstPage }
        .sortedBy { it.firstPage }
        .takeWhile { following -> (following.volume == volume + 1f).also { if (it) volume += 1f } }
        .map { it.copy(volume = it.volume!! - 1f).withLabel(null) }
    return listOf(joined) + movedDown
}

/**
 * The rows to save when a file with [incoming] parts is added to a title that has [existing] ones. A part whose file is
 * gone gets the new file and keeps its progress; one that still has its file is left alone, so an empty result means
 * the file brings nothing new.
 */
fun mergeParts(existing: List<Chapter>, incoming: List<Chapter>, liveSourceIds: Set<String>): List<Chapter> {
    val waiting = existing.filter { it.sourceId !in liveSourceIds }
    if (incoming.size > 1) {
        val whole = waiting.singleOrNull { part -> incoming.all { it.volume == part.volume } }
        val hasNoOtherPart = whole != null && existing.count { it.volume == whole.volume } == 1
        // The title had this file in one piece, with a page to go back to. It stays in one piece.
        if (whole != null && hasNoOtherPart) {
            val pageCount = incoming.sumOf { it.pageCount }
            return listOf(whole.withFile(incoming.first().sourceId, firstPage = 0, pageCount = pageCount))
        }
    }
    return incoming.mapNotNull { part ->
        val same = existing.filter { it.volume == part.volume && it.number == part.number }
        when {
            same.isEmpty() -> part
            same.any { it.sourceId in liveSourceIds } -> null
            else -> same.first().withFile(part.sourceId, part.firstPage, part.pageCount)
        }
    }
}

/** The saved place counts from the start of the file, so it is only kept when the part starts at the same page. */
private fun Chapter.withFile(sourceId: String, firstPage: Int, pageCount: Int): Chapter = copy(
    sourceId = sourceId,
    firstPage = firstPage,
    pageCount = pageCount,
    progressLocator = progressLocator.takeIf { firstPage == this.firstPage },
)
