package app.capsa.feature.reader.image

import app.capsa.core.model.Chapter

data class WebtoonReaderUiState(
    val workTitle: String = "Solo Leveling",
    val episodeTitle: String = "Episode 89",
    val nextEpisodeTitle: String? = null,
    val chapters: List<Chapter> = emptyList(),
    val activeChapterIndex: Int = 0,
    val activeChapterId: String? = null,
    val archiveSource: ComicArchivePageSource? = null,
    val realTiles: List<ComicStripTile> = emptyList(),
    val stripCount: Int = SAMPLE_WEBTOON_STRIP_COUNT,
    val targetStripIndex: Int = 0,
    val scrollSyncToken: Int = 0,
    val sidePaddingDp: Int = 0,
    val autoScrollSpeed: Float = DEFAULT_AUTO_SCROLL_SPEED,
    val autoScrollPlaying: Boolean = false,
    val hudVisible: Boolean = true,
    val sheetExpanded: Boolean = false,
    val brightnessDim: Float = 0f,
) {
    val subtitle: String
        get() = buildString {
            append("Gapless Strip")
            if (sidePaddingDp > 0) append(" · ${sidePaddingDp}dp pad")
            if (archiveSource != null) append(" · ${realTiles.size} tiles")
        }

    companion object {
        const val SAMPLE_WEBTOON_STRIP_COUNT = 12
        const val DEFAULT_AUTO_SCROLL_SPEED = 1.5f
    }
}
