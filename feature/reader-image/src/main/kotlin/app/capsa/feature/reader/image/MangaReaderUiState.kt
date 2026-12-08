package app.capsa.feature.reader.image

import app.capsa.core.model.Chapter
import app.capsa.core.model.ImageReaderPreferences
import app.capsa.core.model.MangaDirection
import app.capsa.core.model.MangaLayoutMode

data class MangaReaderUiState(
    val workTitle: String = "Vagabond",
    val chapterTitle: String = "Ch. 142",
    val chapters: List<Chapter> = emptyList(),
    val activeChapterIndex: Int = 0,
    val activeChapterId: String? = null,
    val prefs: ImageReaderPreferences = ImageReaderPreferences(),
    val archiveSource: ComicArchivePageSource? = null,
    val totalPages: Int = DEFAULT_SAMPLE_PAGE_COUNT,
    val spreads: List<MangaSpread> = buildMangaSpreads(
        totalPages = DEFAULT_SAMPLE_PAGE_COUNT,
        layoutMode = MangaLayoutMode.SINGLE,
    ),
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
                append(" · CBZ")
            }
        }

    fun pageCounterText(spreadIndex: Int): String {
        val spread = spreads.getOrNull(spreadIndex) ?: MangaSpread(0, null)
        return if (spread.secondPageIndex != null) {
            "${spread.primaryPageNumber}–${spread.lastPageNumber} / $totalPages"
        } else {
            "${spread.primaryPageNumber} / $totalPages"
        }
    }

    companion object {
        const val DEFAULT_SAMPLE_PAGE_COUNT = 21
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
    val count = totalPages.coerceAtLeast(1)
    if (layoutMode == MangaLayoutMode.SINGLE) {
        return List(count) { idx -> MangaSpread(firstPageIndex = idx, secondPageIndex = null) }
    }
    val spreads = mutableListOf<MangaSpread>()
    var i = 0
    while (i < count) {
        val second = if (i + 1 < count) i + 1 else null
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
