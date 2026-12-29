package app.capsa.core.model

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class MediaType {
    BOOK,
    MANGA,
    WEBTOON,
    AUDIOBOOK,
}

@Serializable
enum class ReadingStatus {
    UNTRACKED,
    PLAN_TO_READ,
    READING,
    COMPLETED,
    ON_HOLD,
    DROPPED,
}

@Serializable
enum class SourceType {
    LOCAL_FILE,
    OPDS,
    KAVITA,
    KOMGA,
    SUWAYOMI,
    JS_PLUGIN,

    /** A series followed on a website: the address is the chapter being read, and its pages are only cached. */
    WEB,

    /** A file on the reader's own Capsa Server, by its id there. */
    CAPSA_SERVER,
}

@Serializable
enum class FileFormat {
    EPUB,
    CBZ,
    CBR,
    CB7,
    PDF,
    STREAM,
}

@Serializable
enum class SecurityStatus {
    CHECKING,
    VERIFIED,
    SANITIZED,
    REJECTED,
    UNVERIFIED,
}

@Serializable
enum class AnnotationType {
    BOOKMARK,
    HIGHLIGHT,
    NOTE,
}

@Serializable
enum class CollectionKind {
    SHELF,
    RANKED_LIST,
    TIER_LIST,
}

@Serializable
data class Work(
    val id: String = UuidV7.generate(),
    val mediaType: MediaType,
    val title: String,
    val sortTitle: String = title,
    val originalTitle: String? = null,
    val authors: List<String> = emptyList(),
    val description: String? = null,
    val tags: List<String> = emptyList(),
    val coverLocalPath: String? = null,
    val coverRemoteUrl: String? = null,
    val status: ReadingStatus = ReadingStatus.READING,
    val personalRating: Float? = null, // 0.0 - 10.0
    val personalNotes: String? = null,
    val wishlistOrder: Int? = null,
    val libraryOrder: Int? = null,
    val progressPercent: Float = 0f,
    val currentChapterLabel: String? = null,
    val externalSourceLabel: String? = null, // e.g., "Open Library", "AniList", "Hardcover"
    val externalIds: Map<String, String> = emptyMap(),
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
    val lastReadAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    /** Goes up when the progress is set back, so an older and higher percentage from another device does not win. */
    val readingRound: Int = 0,
) {
    /** Only a planned book without a file stays out of the library; Next Reads lists it. */
    fun isInLibrary(workIdsWithFile: Set<String>): Boolean =
        status != ReadingStatus.PLAN_TO_READ || id in workIdsWithFile

    /** The status a book gets when it is taken off Next Reads. */
    fun statusOffNextReads(): ReadingStatus =
        if (progressPercent > 0f) ReadingStatus.READING else ReadingStatus.UNTRACKED
}

/**
 * The furthest a followed web series gets by itself. Its progress is that of the current chapter, and finishing a
 * chapter does not finish the series.
 */
const val MAX_WEB_SERIES_PROGRESS = 0.99f

@Serializable
data class WorkSource(
    val id: String = UuidV7.generate(),
    val workId: String,
    val sourceType: SourceType,
    val displayName: String,
    val uriOrRemoteId: String,
    val format: FileFormat,
    val localCachePath: String? = null,
    /**
     * SHA-256 of the file as it was received, in lowercase hex. A comic converted to CBZ keeps the hash of the original.
     * Null for a website, and for a comic converted before hashes were recorded.
     */
    val contentHash: String? = null,
    val securityStatus: SecurityStatus = SecurityStatus.UNVERIFIED,
    val securitySummary: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
)

@Serializable
data class Chapter(
    val id: String = UuidV7.generate(),
    val workId: String,
    val sourceId: String,
    val number: Float? = null,
    val volume: Float? = null,
    val title: String,
    val isRead: Boolean = false,
    val isDownloaded: Boolean = true,
    /** Where it starts in its file, for a comic: a file can hold several volumes. */
    val firstPage: Int = 0,
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    val progressLocator: String? = null,
    val lastReadAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
)

@Serializable
data class Annotation(
    val id: String = UuidV7.generate(),
    val workId: String,
    val chapterId: String? = null,
    val type: AnnotationType,
    val locatorJson: String,
    val quoteText: String? = null,
    val noteText: String? = null,
    val colorHex: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
)

@Serializable
data class ReadingCollection(
    val id: String = UuidV7.generate(),
    val name: String,
    val description: String? = null,
    val kind: CollectionKind,
    val parentCollectionId: String? = null,
    val sortOrder: Int? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
)

@Serializable
data class CollectionEntry(
    val collectionId: String,
    val workId: String,
    val rankPosition: Int,
    val tierLabel: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class ReadingSession(
    val id: String = UuidV7.generate(),
    val workId: String,
    val mediaType: MediaType,
    val startedAt: Long,
    val endedAt: Long,
    val durationSeconds: Long,
    val pagesOrPercentDelta: Float = 0f,
    val deviceId: String = "android-local",
)

@Serializable
enum class FindingSeverity {
    INFO,
    SANITIZED,
    BLOCKED,
}

@Serializable
data class SecurityFinding(
    val code: String,
    val title: String,
    val detail: String,
    val severity: FindingSeverity,
)

@Serializable
data class SecurityReport(
    val fileName: String,
    val detectedFormat: FileFormat?,
    val status: SecurityStatus,
    val headline: String,
    val summary: String,
    val findings: List<SecurityFinding> = emptyList(),
    val outputFilePath: String? = null,
    val workId: String? = null,
    val isDuplicate: Boolean = false,
    val durationMs: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Serializable
data class CatalogSearchItem(
    val externalId: String,
    val provider: String, // "Open Library", "AniList", "Hardcover", "MangaUpdates"
    val mediaType: MediaType,
    val title: String,
    val authors: List<String>,
    val coverUrl: String?,
    val description: String?,
    val year: Int? = null,
    val communityScore: Float? = null,
    val pageOrChapterHint: String? = null,
    val tags: List<String> = emptyList(),
) {
    val externalIds: Map<String, String>
        get() = mapOf(provider.lowercase(Locale.ROOT).replace(" ", "_") to externalId)

    fun toWork(): Work = Work(
        mediaType = mediaType,
        title = title,
        authors = authors,
        description = description,
        tags = tags,
        coverRemoteUrl = coverUrl,
        externalSourceLabel = provider,
        externalIds = externalIds,
    )
}

@Serializable
enum class BaseThemeMode {
    DARK,
    AMOLED,
    LIGHT,
}

@Serializable
enum class AccentPreset(val label: String, val accentArgb: Long, val tintArgb: Long) {
    PURE_MONO("Pure Mono", 0xFFFFFFFFL, 0xFF09090BL),
    WARM_AMBER("Warm Amber", 0xFFD4AF6AL, 0xFF1A1610L),
    LINEAR_INDIGO("Linear Indigo", 0xFF818CF8L, 0xFF101322L),
    ROMAN_CRIMSON("Roman Crimson", 0xFFE06C62L, 0xFF1C1111L),
    MUTED_SAGE("Muted Sage", 0xFF7FA68EL, 0xFF101914L),
    MATERIAL_YOU("Material You", 0xFFA6C8FFL, 0xFF11151CL),
    CUSTOM("Custom", 0xFFFFFFFFL, 0xFF09090BL),
}

@Serializable
data class ThemePreferences(
    val baseMode: BaseThemeMode = BaseThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.PURE_MONO,
    val customAccentArgb: Long = 0xFFFFFFFFL,
    val surfaceTintStrength: Float = 0f, // 0.0f (Pure Neutral) .. 0.15f (Subtle Wash)
    val useMaterialYou: Boolean = false,
    val appFontId: String = "system_sans",
    val hasCompletedOnboarding: Boolean = false,
)

@Serializable
enum class BookReaderTheme {
    LIGHT,
    SEPIA,
    DARK,
    AMOLED,
}

@Serializable
enum class BookPageTurnAnimation {
    SLIDE,
    CURL_3D,
    FADE,
    NONE,
}

@Serializable
enum class BookProgressBarMode {
    BOOK,
    CHAPTER,
}

@Serializable
enum class ReaderStatusBarSlot {
    LEFT,
    CENTER,
    RIGHT,
}

@Serializable
enum class ReaderStatusBarItem {
    BOOK_PAGE_OF_TOTAL,
    BOOK_PAGE_COMPACT,
    BOOK_PAGES_LEFT,
    BOOK_PERCENT,
    CHAPTER_PAGE_OF_TOTAL,
    CHAPTER_PAGE_COMPACT,
    CHAPTER_PAGES_LEFT,
    CHAPTER_PERCENT,
    CHAPTER_NUMBER,
    CHAPTER_TITLE,
    BOOK_TITLE,
    CLOCK,
    BATTERY,
}

@Serializable
data class ReaderStatusBarConfig(
    val enabled: Boolean = true,
    val leftItems: List<ReaderStatusBarItem> = listOf(ReaderStatusBarItem.CHAPTER_PAGES_LEFT),
    val centerItems: List<ReaderStatusBarItem> = listOf(ReaderStatusBarItem.BOOK_PAGE_OF_TOTAL),
    val rightItems: List<ReaderStatusBarItem> = listOf(ReaderStatusBarItem.BOOK_PERCENT),
) {
    fun itemsFor(slot: ReaderStatusBarSlot): List<ReaderStatusBarItem> = when (slot) {
        ReaderStatusBarSlot.LEFT -> leftItems
        ReaderStatusBarSlot.CENTER -> centerItems
        ReaderStatusBarSlot.RIGHT -> rightItems
    }

    fun withSlotItems(
        slot: ReaderStatusBarSlot,
        items: List<ReaderStatusBarItem>,
    ): ReaderStatusBarConfig = when (slot) {
        ReaderStatusBarSlot.LEFT -> copy(leftItems = items)
        ReaderStatusBarSlot.CENTER -> copy(centerItems = items)
        ReaderStatusBarSlot.RIGHT -> copy(rightItems = items)
    }

    val allItems: List<ReaderStatusBarItem>
        get() = leftItems + centerItems + rightItems
}

@Serializable
data class BookReaderPreferences(
    val fontFamily: String = "Literata",
    val fontSizeSp: Float = 18f,
    val lineHeight: Float = 1.65f,
    val horizontalMarginDp: Int = 22,
    val theme: BookReaderTheme = BookReaderTheme.DARK,
    val translationTargetLanguage: String = "",
    val onlineTranslationAccepted: Boolean = false,
    val volumeKeysTurnPages: Boolean = false,
    val pageTurnAnimation: BookPageTurnAnimation = BookPageTurnAnimation.SLIDE,
    val progressBarMode: BookProgressBarMode = BookProgressBarMode.BOOK,
    val statusBar: ReaderStatusBarConfig = ReaderStatusBarConfig(),
)

@Serializable
enum class MangaDirection {
    RTL,
    LTR,
}

@Serializable
enum class MangaLayoutMode {
    SINGLE,
    DOUBLE_SPREAD,
}

@Serializable
data class ImageReaderPreferences(
    val direction: MangaDirection = MangaDirection.RTL,
    val layoutMode: MangaLayoutMode = MangaLayoutMode.SINGLE,
    val autoCropMargins: Boolean = true,
    val webtoonSidePaddingDp: Int = 0,
    val webtoonAutoScrollSpeed: Float = 0f,
)
