package app.capsa.feature.reader.image

import app.capsa.core.model.Chapter

data class WebtoonReaderUiState(
    val workTitle: String = "Untitled Webtoon",
    val episodeTitle: String = "Episode 1",
    val nextEpisodeTitle: String? = null,
    val chapters: List<Chapter> = emptyList(),
    val activeChapterIndex: Int = 0,
    val activeChapterId: String? = null,
    val archiveSource: ComicArchivePageSource? = null,
    val isOpening: Boolean = true,
    /** Why there is nothing to read, when the server could not give the file. */
    val problem: String? = null,
    /** A chapter that was just read on another device, for the reader to go to. */
    val placeElsewhere: Chapter? = null,
    val realTiles: List<ComicStripTile> = emptyList(),
    val stripCount: Int = 0,
    val canCutFile: Boolean = false,
    /** Where the reader is, for the list to go to when it opens or changes size. */
    val targetStrip: StripPlace = StripPlace(),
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
        const val DEFAULT_AUTO_SCROLL_SPEED = 1.5f
    }
}
