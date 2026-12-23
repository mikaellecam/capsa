package app.capsa.core.model

/**
 * Single source of truth for picking which chapter "Continue Reading" opens: the one that was open
 * last, even when it is finished or earlier than others already read. A work that was never opened
 * starts at its first unread chapter.
 */
fun computeResumeChapterIndex(chapters: List<Chapter>): Int =
    chapters.withIndex()
        .filter { it.value.lastReadAt != null }
        .maxWithOrNull(compareBy<IndexedValue<Chapter>> { it.value.lastReadAt }.thenBy { it.index })
        ?.index
        ?: chapters.indexOfFirst { !it.isRead }.coerceAtLeast(0)
