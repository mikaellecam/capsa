package app.capsa.core.model

/**
 * Single source of truth for picking which chapter "Continue Reading" opens across Library
 * and Book Details: prefers the first unread in-progress chapter, then the first unread chapter,
 * falling back to 0 when everything is read or the list is empty.
 */
fun computeResumeChapterIndex(chapters: List<Chapter>): Int {
    val inProgress = chapters.indexOfFirst { !it.isRead && it.currentPage > 0 }
    if (inProgress >= 0) return inProgress
    return chapters.indexOfFirst { !it.isRead }.takeIf { it >= 0 } ?: 0
}
