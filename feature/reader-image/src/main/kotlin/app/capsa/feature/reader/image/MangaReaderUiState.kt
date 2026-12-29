package app.capsa.feature.reader.image

import app.capsa.core.model.Chapter
import app.capsa.core.model.ImageReaderPreferences
import app.capsa.core.model.MangaDirection
import app.capsa.core.model.MangaLayoutMode

data class MangaReaderUiState(
    val workTitle: String = "Untitled Manga",
    val chapterTitle: String = "Chapter 1",
    val chapters: List<Chapter> = emptyList(),
    val activeChapterIndex: Int = 0,
    val activeChapterId: String? = null,
    val prefs: ImageReaderPreferences = ImageReaderPreferences(),
    val archiveSource: ComicArchivePageSource? = null,
    val isOpening: Boolean = true,
    /** Why there is nothing to read, when the server could not give the file. */
    val problem: String? = null,
    /** A chapter that was just read on another device, for the reader to go to. */
    val placeElsewhere: Chapter? = null,
    val totalPages: Int = 0,
    /** Where the chapter starts in its file. Every other page index counts from there. */
    val firstPageInFile: Int = 0,
    val canCutFile: Boolean = false,
    val spreads: List<MangaSpread> = emptyList(),
    val currentPageZeroBased: Int = 0,
    val targetSpreadIndex: Int = 0,
    val pagerSyncToken: Int = 0,
    val hudVisible: Boolean = true,
    val sheetExpanded: Boolean = false,
    val brightnessDim: Float = 0f,
    val activeZoomScale: Float = 1f,
    val zoomResetToken: Int = 0,
) {
    val isRtl: Boolean
        get() = prefs.direction == MangaDirection.RTL

    val subtitle: String
        get() = buildString {
            append(if (isRtl) "RTL Manga" else "LTR Comics")
            append(" · ")
            append(if (prefs.layoutMode == MangaLayoutMode.DOUBLE_SPREAD) "Spread" else "Single")
            if (archiveSource != null) {
                append(if (archiveSource.isStreamed) " · Capsa Server" else " · CBZ")
            }
        }

    fun pageCounterText(spreadIndex: Int): String {
        if (totalPages <= 0 || spreads.isEmpty()) return "0 / 0"
        val spread = spreads.getOrNull(spreadIndex) ?: MangaSpread(0, null)
        return if (spread.secondPageIndex != null) {
            "${spread.primaryPageNumber}–${spread.lastPageNumber} / $totalPages"
        } else {
            "${spread.primaryPageNumber} / $totalPages"
        }
    }
}

data class MangaSpread(
    val firstPageIndex: Int,
    val secondPageIndex: Int?,
) {
    val primaryPageNumber: Int get() = firstPageIndex + 1
    val lastPageNumber: Int get() = (secondPageIndex ?: firstPageIndex) + 1
}

internal fun buildMangaSpreads(
    totalPages: Int,
    layoutMode: MangaLayoutMode,
): List<MangaSpread> {
    if (totalPages <= 0) return emptyList()
    if (layoutMode == MangaLayoutMode.SINGLE) {
        return List(totalPages) { idx -> MangaSpread(firstPageIndex = idx, secondPageIndex = null) }
    }
    val spreads = mutableListOf<MangaSpread>()
    var i = 0
    while (i < totalPages) {
        val second = if (i + 1 < totalPages) i + 1 else null
        spreads += MangaSpread(firstPageIndex = i, secondPageIndex = second)
        i += 2
    }
    return spreads
}

internal fun findSpreadIndexForPage(
    spreads: List<MangaSpread>,
    pageIndex: Int,
): Int {
    val found = spreads.indexOfFirst { spread ->
        spread.firstPageIndex == pageIndex || spread.secondPageIndex == pageIndex
    }
    return if (found >= 0) found else 0
}
