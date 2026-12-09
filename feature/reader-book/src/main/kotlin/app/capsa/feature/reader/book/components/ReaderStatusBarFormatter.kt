package app.capsa.feature.reader.book.components

import app.capsa.core.model.ReaderStatusBarConfig
import app.capsa.core.model.ReaderStatusBarItem
import app.capsa.core.model.ReaderStatusBarSlot
import kotlin.math.roundToInt

internal data class ReaderStatusBarData(
    val bookTitle: String,
    val chapterTitle: String,
    val chapterNumber: Int,
    val totalChapters: Int,
    val chapterPage: Int,
    val chapterTotalPages: Int,
    val bookPage: Int,
    val bookTotalPages: Int,
    val isPdf: Boolean,
    val clockLabel: String,
    val batteryPercent: Int?,
)

internal data class StatusBarPreset(
    val id: String,
    val label: String,
    val config: ReaderStatusBarConfig,
)

internal data class StatusBarItemDescriptor(
    val item: ReaderStatusBarItem,
    val title: String,
    val description: String,
)

internal object ReaderStatusBarFormatter {

    val sampleData = ReaderStatusBarData(
        bookTitle = "Iron Gold",
        chapterTitle = "The Fall of Mercury",
        chapterNumber = 7,
        totalChapters = 80,
        chapterPage = 3,
        chapterTotalPages = 10,
        bookPage = 24,
        bookTotalPages = 1027,
        isPdf = false,
        clockLabel = "20:30",
        batteryPercent = 88,
    )

    val presets: List<StatusBarPreset> = listOf(
        StatusBarPreset(
            id = "balanced",
            label = "Balanced",
            config = ReaderStatusBarConfig(
                enabled = true,
                leftItems = listOf(ReaderStatusBarItem.CHAPTER_PAGES_LEFT),
                centerItems = listOf(ReaderStatusBarItem.BOOK_PAGE_OF_TOTAL),
                rightItems = listOf(ReaderStatusBarItem.BOOK_PERCENT),
            ),
        ),
        StatusBarPreset(
            id = "chapter_focus",
            label = "Chapter Focus",
            config = ReaderStatusBarConfig(
                enabled = true,
                leftItems = listOf(ReaderStatusBarItem.CHAPTER_PAGE_OF_TOTAL),
                centerItems = listOf(ReaderStatusBarItem.CHAPTER_PAGES_LEFT),
                rightItems = listOf(ReaderStatusBarItem.CHAPTER_PERCENT),
            ),
        ),
        StatusBarPreset(
            id = "classic_center",
            label = "Classic Center",
            config = ReaderStatusBarConfig(
                enabled = true,
                leftItems = emptyList(),
                centerItems = listOf(
                    ReaderStatusBarItem.BOOK_PAGE_OF_TOTAL,
                    ReaderStatusBarItem.BOOK_PERCENT,
                ),
                rightItems = emptyList(),
            ),
        ),
        StatusBarPreset(
            id = "telemetry",
            label = "Full Stats",
            config = ReaderStatusBarConfig(
                enabled = true,
                leftItems = listOf(
                    ReaderStatusBarItem.CHAPTER_PAGES_LEFT,
                    ReaderStatusBarItem.CHAPTER_PERCENT,
                ),
                centerItems = listOf(ReaderStatusBarItem.BOOK_PAGE_COMPACT),
                rightItems = listOf(
                    ReaderStatusBarItem.BOOK_PERCENT,
                    ReaderStatusBarItem.CLOCK,
                ),
            ),
        ),
        StatusBarPreset(
            id = "minimal",
            label = "Minimal",
            config = ReaderStatusBarConfig(
                enabled = true,
                leftItems = listOf(ReaderStatusBarItem.CHAPTER_PAGES_LEFT),
                centerItems = emptyList(),
                rightItems = listOf(ReaderStatusBarItem.BOOK_PERCENT),
            ),
        ),
    )

    val descriptors: List<StatusBarItemDescriptor> = listOf(
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.CHAPTER_PAGES_LEFT,
            title = "Pages left in chapter",
            description = "Remaining pages before the next chapter",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.CHAPTER_PAGE_OF_TOTAL,
            title = "Chapter page (Page n of nn)",
            description = "Current page within the active chapter",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.CHAPTER_PAGE_COMPACT,
            title = "Chapter page (n/nn)",
            description = "Compact page counter for the current chapter",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.CHAPTER_PERCENT,
            title = "Chapter percentage",
            description = "Completion percentage of the current chapter",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.BOOK_PAGE_OF_TOTAL,
            title = "Book page (Page n of nn)",
            description = "Current page across the entire book",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.BOOK_PAGE_COMPACT,
            title = "Book page (n/nn)",
            description = "Compact global page counter",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.BOOK_PAGES_LEFT,
            title = "Pages left in book",
            description = "Remaining pages until the end of the book",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.BOOK_PERCENT,
            title = "Global book percentage",
            description = "Overall completion percentage of the book",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.CHAPTER_NUMBER,
            title = "Chapter number",
            description = "Current chapter index out of total chapters",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.CHAPTER_TITLE,
            title = "Chapter title",
            description = "Name of the active chapter",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.BOOK_TITLE,
            title = "Book title",
            description = "Title of the current book",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.CLOCK,
            title = "Current time",
            description = "Device clock updated every minute",
        ),
        StatusBarItemDescriptor(
            item = ReaderStatusBarItem.BATTERY,
            title = "Battery level",
            description = "Current device battery percentage",
        ),
    )

    fun descriptorFor(item: ReaderStatusBarItem): StatusBarItemDescriptor =
        descriptors.first { it.item == item }

    fun formatSlot(
        items: List<ReaderStatusBarItem>,
        data: ReaderStatusBarData,
    ): String = items
        .mapNotNull { formatItem(it, data).takeIf { label -> label.isNotBlank() } }
        .joinToString("  ·  ")

    fun formatItem(
        item: ReaderStatusBarItem,
        data: ReaderStatusBarData,
    ): String {
        val safeBookTotal = data.bookTotalPages.coerceAtLeast(1)
        val safeBookPage = data.bookPage.coerceIn(1, safeBookTotal)
        val safeChapterTotal = data.chapterTotalPages.coerceAtLeast(1)
        val safeChapterPage = data.chapterPage.coerceIn(1, safeChapterTotal)
        val safeTotalChapters = data.totalChapters.coerceAtLeast(1)
        val safeChapterNum = data.chapterNumber.coerceIn(1, safeTotalChapters)
        return when (item) {
            ReaderStatusBarItem.BOOK_PAGE_OF_TOTAL -> "Page $safeBookPage of $safeBookTotal"
            ReaderStatusBarItem.BOOK_PAGE_COMPACT -> "$safeBookPage/$safeBookTotal"
            ReaderStatusBarItem.BOOK_PAGES_LEFT -> formatRemaining(safeBookTotal - safeBookPage, "book")
            ReaderStatusBarItem.BOOK_PERCENT -> "${computePercent(safeBookPage, safeBookTotal)}%"
            ReaderStatusBarItem.CHAPTER_PAGE_OF_TOTAL -> "Page $safeChapterPage of $safeChapterTotal"
            ReaderStatusBarItem.CHAPTER_PAGE_COMPACT -> "$safeChapterPage/$safeChapterTotal"
            ReaderStatusBarItem.CHAPTER_PAGES_LEFT -> formatRemaining(safeChapterTotal - safeChapterPage, "ch.")
            ReaderStatusBarItem.CHAPTER_PERCENT -> "${computePercent(safeChapterPage, safeChapterTotal)}%"
            ReaderStatusBarItem.CHAPTER_NUMBER -> if (data.isPdf) {
                "Page $safeBookPage/$safeBookTotal"
            } else {
                "Ch. $safeChapterNum/$safeTotalChapters"
            }
            ReaderStatusBarItem.CHAPTER_TITLE -> data.chapterTitle.trim()
            ReaderStatusBarItem.BOOK_TITLE -> data.bookTitle.trim()
            ReaderStatusBarItem.CLOCK -> data.clockLabel
            ReaderStatusBarItem.BATTERY -> data.batteryPercent?.let { "$it%" }.orEmpty()
        }
    }

    fun summarizeConfig(config: ReaderStatusBarConfig): String {
        if (!config.enabled || config.allItems.isEmpty()) return "Hidden while reading"
        val parts = buildList {
            val left = formatSlot(config.leftItems, sampleData)
            val center = formatSlot(config.centerItems, sampleData)
            val right = formatSlot(config.rightItems, sampleData)
            if (left.isNotEmpty()) add("L: $left")
            if (center.isNotEmpty()) add("C: $center")
            if (right.isNotEmpty()) add("R: $right")
        }
        return parts.joinToString("  |  ")
    }

    fun slotLabel(slot: ReaderStatusBarSlot): String = when (slot) {
        ReaderStatusBarSlot.LEFT -> "Left"
        ReaderStatusBarSlot.CENTER -> "Center"
        ReaderStatusBarSlot.RIGHT -> "Right"
    }

    private fun formatRemaining(remaining: Int, unit: String): String = when {
        remaining <= 0 -> if (unit == "book") "End of book" else "Last page"
        else -> "$remaining left in $unit"
    }

    private fun computePercent(current: Int, total: Int): Int {
        if (total <= 1) return 100
        return ((current.toFloat() / total.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }
}
